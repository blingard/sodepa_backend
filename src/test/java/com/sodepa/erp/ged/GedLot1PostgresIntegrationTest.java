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
    @DisplayName("Le compteur chronologique s'incrémente séquentiellement et atomiquement sous PostgreSQL")
    void atomicChronoIncrementsSequentiallyInPostgres() {
        GedTypeDocumentEntity type = creerTypePublication();
        GedChronoService chronoService = new GedChronoService(compteurRepository);

        String c1 = chronoService.nextChrono("default", type, "DG", LocalDate.of(2026, 12, 8));
        String c2 = chronoService.nextChrono("default", type, "DG", LocalDate.of(2026, 12, 8));

        assertThat(c1).isEqualTo("PUB/2026/0001");
        assertThat(c2).isEqualTo("PUB/2026/0002");
    }

    @Test
    @DisplayName("La contrainte PostgreSQL chk_ged_doc_public_externe_guard bloque un brouillon marqué publié en externe")
    void postgresCheckConstraintBlocksDraftExternalPublication() {
        GedTypeDocumentEntity type = creerTypePublication();
        String chrono = new GedChronoService(compteurRepository)
                .nextChrono("default", type, "DG", LocalDate.of(2026, 12, 8));

        GedDocumentEntity unsafeDraft = GedDocumentEntity.builder()
                .id(UUID.randomUUID())
                .tenantId("default")
                .numeroChrono(chrono)
                .publicSlug("unsafe-draft-1")
                .titre("Brouillon interdit en externe")
                .typeDocument(type)
                .statutCycleVie(DocumentLifecycleStatus.BROUILLON)
                .niveauConfidentialite(ConfidentialityLevel.PUBLIC_EXTERNE)
                .auteurId("u1")
                .publieExterneLe(Instant.now())
                .creeLe(Instant.now())
                .build();

        DataIntegrityViolationException ex = assertThrows(
                DataIntegrityViolationException.class,
                () -> documentRepository.saveAndFlush(unsafeDraft));
        assertThat(chainMessages(ex)).contains("chk_ged_doc_public_externe_guard");
    }

    @Test
    @DisplayName("La contrainte PostgreSQL chk_ged_doc_public_externe_guard bloque un document confidentiel publié en externe")
    void postgresCheckConstraintBlocksConfidentialExternalPublication() {
        GedTypeDocumentEntity type = creerTypePublication();
        String chrono = new GedChronoService(compteurRepository)
                .nextChrono("default", type, "DG", LocalDate.of(2026, 12, 8));

        GedDocumentEntity unsafeConf = GedDocumentEntity.builder()
                .id(UUID.randomUUID())
                .tenantId("default")
                .numeroChrono(chrono)
                .publicSlug("unsafe-conf-2")
                .titre("Confidentiel interdit en externe")
                .typeDocument(type)
                .statutCycleVie(DocumentLifecycleStatus.VALIDE_PUBLIE)
                .niveauConfidentialite(ConfidentialityLevel.CONFIDENTIEL)
                .auteurId("u1")
                .publieExterneLe(Instant.now())
                .creeLe(Instant.now())
                .build();

        DataIntegrityViolationException ex = assertThrows(
                DataIntegrityViolationException.class,
                () -> documentRepository.saveAndFlush(unsafeConf));
        assertThat(chainMessages(ex)).contains("chk_ged_doc_public_externe_guard");
    }

    @Test
    @DisplayName("La contrainte PostgreSQL autorise une publication PUBLIC_EXTERNE valide et chaîne l'audit SHA-256")
    void postgresCheckConstraintAllowsValidExternalPublicationAndAuditChaining() {
        GedTypeDocumentEntity type = creerTypePublication();
        String chrono = new GedChronoService(compteurRepository)
                .nextChrono("default", type, "DG", LocalDate.of(2026, 12, 8));

        GedDocumentEntity validDoc = documentRepository.saveAndFlush(GedDocumentEntity.builder()
                .id(UUID.randomUUID())
                .tenantId("default")
                .numeroChrono(chrono)
                .publicSlug("valid-pub-" + UUID.randomUUID().toString().substring(0, 8))
                .titre("Communiqué public autorisé")
                .typeDocument(type)
                .statutCycleVie(DocumentLifecycleStatus.VALIDE_PUBLIE)
                .niveauConfidentialite(ConfidentialityLevel.PUBLIC_EXTERNE)
                .auteurId("u1")
                .publieExterneLe(Instant.now())
                .creeLe(Instant.now())
                .build());

        assertThat(validDoc.getId()).isNotNull();
        assertThat(validDoc.getPublieExterneLe()).isNotNull();

        PostgresGedAuditAnalyticsAdapter pgAnalytics = new PostgresGedAuditAnalyticsAdapter(auditRepository);
        GedAuditChainService auditChainService = new GedAuditChainService(auditRepository, pgAnalytics);
        auditChainService.record("default", validDoc.getId(), null, "DOCUMENT_CREATED", "u1", "user1", "DG",
                ConfidentialityLevel.PUBLIC_EXTERNE, DocumentLifecycleStatus.VALIDE_PUBLIE, true, true, "127.0.0.1", Map.of());
        auditChainService.record("default", validDoc.getId(), null, "DOCUMENT_READ", "u1", "user1", "DG",
                ConfidentialityLevel.PUBLIC_EXTERNE, DocumentLifecycleStatus.VALIDE_PUBLIE, true, true, "127.0.0.1", Map.of());

        List<GedAuditEvenementEntity> trail = auditChainService.listDocumentAudit("default", validDoc.getId(), 10);
        assertThat(trail).hasSize(2);
        assertThat(trail.get(0).getHashChainage())
                .hasSize(64)
                .isNotEqualTo(trail.get(1).getHashChainage());
        assertThat(trail.get(1).getHashChainage()).hasSize(64);
    }

    private GedTypeDocumentEntity creerTypePublication() {
        return typeRepository.saveAndFlush(GedTypeDocumentEntity.builder()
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
    }

    private static String chainMessages(Throwable throwable) {
        StringBuilder sb = new StringBuilder();
        Throwable current = throwable;
        while (current != null) {
            if (current.getMessage() != null) {
                sb.append(current.getMessage()).append('\n');
            }
            current = current.getCause();
        }
        return sb.toString();
    }
}
