package com.sodepa.erp.ged;

import com.sodepa.erp.ged.core.application.GedAuditChainService;
import com.sodepa.erp.ged.core.application.GedChronoService;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;
import com.sodepa.erp.ged.core.domain.DocumentRetentionDisposition;
import com.sodepa.erp.ged.core.infrastructure.analytics.PostgresGedAuditAnalyticsAdapter;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAuditEvenementEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedTypeDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAuditEvenementRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedChronoCompteurRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedTypeDocumentRepository;
import com.sodepa.erp.support.PostgresIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("Intégration PostgreSQL Lot 1 : chrono atomique, garde SQL PUBLIC_EXTERNE et audit SHA-256")
class GedLot1PostgresIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private GedTypeDocumentRepository typeRepository;

    @Autowired
    private GedChronoCompteurRepository compteurRepository;

    @Autowired
    private GedDocumentRepository documentRepository;

    @Autowired
    private GedAuditEvenementRepository auditRepository;

    @Test
    @DisplayName("La contrainte PostgreSQL chk_ged_doc_public_externe_guard bloque toute publication externe non autorisée")
    void postgresCheckConstraintBlocksUnsafeExternalPublication() {
        GedTypeDocumentEntity type = typeRepository.saveAndFlush(GedTypeDocumentEntity.builder()
                .id(UUID.randomUUID())
                .code("IT_TYPE_PUB_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .libelle("Type Test Pub")
                .famille("PUBLICATION")
                .patternChrono("PUB/{AAAA}/{SEQ:04d}")
                .confidentialiteDefaut(ConfidentialityLevel.PUBLIC_EXTERNE)
                .duaAnnees(10)
                .sortFinal(DocumentRetentionDisposition.CONSERVATION_DEFINITIVE)
                .creeLe(Instant.now())
                .build());

        GedChronoService chronoService = new GedChronoService(compteurRepository);
        String c1 = chronoService.nextChrono("default", type, "DG", LocalDate.of(2026, 12, 8));
        String c2 = chronoService.nextChrono("default", type, "DG", LocalDate.of(2026, 12, 8));
        assertThat(c1).isEqualTo("PUB/2026/0001");
        assertThat(c2).isEqualTo("PUB/2026/0002");

        // 1. Brouillon avec publie_externe_le non nul -> rejeté au niveau SQL
        GedDocumentEntity unsafeDraft = GedDocumentEntity.builder()
                .id(UUID.randomUUID())
                .tenantId("default")
                .numeroChrono(c1)
                .publicSlug("unsafe-draft-1")
                .titre("Brouillon interdit en externe")
                .typeDocument(type)
                .statutCycleVie(DocumentLifecycleStatus.BROUILLON)
                .niveauConfidentialite(ConfidentialityLevel.PUBLIC_EXTERNE)
                .auteurId("u1")
                .publieExterneLe(Instant.now())
                .creeLe(Instant.now())
                .build();
        assertThrows(DataIntegrityViolationException.class, () -> documentRepository.saveAndFlush(unsafeDraft));

        // 2. Document CONFIDENTIEL VALIDE_PUBLIE avec publie_externe_le non nul -> rejeté au niveau SQL
        GedDocumentEntity unsafeConf = GedDocumentEntity.builder()
                .id(UUID.randomUUID())
                .tenantId("default")
                .numeroChrono(c2)
                .publicSlug("unsafe-conf-2")
                .titre("Confidentiel interdit en externe")
                .typeDocument(type)
                .statutCycleVie(DocumentLifecycleStatus.VALIDE_PUBLIE)
                .niveauConfidentialite(ConfidentialityLevel.CONFIDENTIEL)
                .auteurId("u1")
                .publieExterneLe(Instant.now())
                .creeLe(Instant.now())
                .build();
        assertThrows(DataIntegrityViolationException.class, () -> documentRepository.saveAndFlush(unsafeConf));

        // 3. Chaînage SHA-256 réel en base PostgreSQL
        PostgresGedAuditAnalyticsAdapter pgAnalytics = new PostgresGedAuditAnalyticsAdapter(auditRepository);
        GedAuditChainService auditChainService = new GedAuditChainService(auditRepository, pgAnalytics);
        UUID docRef = UUID.randomUUID();
        auditChainService.record("default", docRef, null, "DOCUMENT_CREATED", "u1", "user1", "DG",
                ConfidentialityLevel.PUBLIC_EXTERNE, DocumentLifecycleStatus.BROUILLON, false, true, "127.0.0.1", Map.of());
        auditChainService.record("default", docRef, null, "DOCUMENT_READ", "u1", "user1", "DG",
                ConfidentialityLevel.TRES_CONFIDENTIEL, DocumentLifecycleStatus.VALIDE_PUBLIE, false, true, "127.0.0.1", Map.of());

        List<GedAuditEvenementEntity> trail = auditChainService.listDocumentAudit("default", docRef, 10);
        assertThat(trail).hasSize(2);
        assertThat(trail.get(0).getHashChainage()).hasSize(64).isNotEqualTo(trail.get(1).getHashChainage());
    }
}
