package com.sodepa.erp.ged;

import com.sodepa.erp.ged.core.application.GedAclEvaluator;
import com.sodepa.erp.ged.core.application.GedAuditChainService;
import com.sodepa.erp.ged.core.application.GedChronoService;
import com.sodepa.erp.ged.core.application.GedDossierService;
import com.sodepa.erp.ged.core.application.GedLockService;
import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;
import com.sodepa.erp.ged.core.domain.DocumentRetentionDisposition;
import com.sodepa.erp.ged.core.infrastructure.analytics.PostgresGedAuditAnalyticsAdapter;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAuditEvenementEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedTypeDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedVerrouEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAclRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAuditEvenementRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedChronoCompteurRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDossierRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedTypeDocumentRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedVerrouRepository;
import com.sodepa.erp.ged.core.spi.GedDirectoryPort;
import com.sodepa.erp.ged.core.spi.GedDistributedLockPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import com.sodepa.erp.support.PostgresIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("Intégration PostgreSQL Lot 2 : persistance ged_verrou, FOR UPDATE, unicité token et force-unlock SHA-256")
class GedLot2PostgresIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private GedTypeDocumentRepository typeRepository;

    @Autowired
    private GedChronoCompteurRepository compteurRepository;

    @Autowired
    private GedDocumentRepository documentRepository;

    @Autowired
    private GedDossierRepository dossierRepository;

    @Autowired
    private GedAclRepository aclRepository;

    @Autowired
    private GedAuditEvenementRepository auditRepository;

    @Autowired
    private GedVerrouRepository verrouRepository;

    @Test
    @DisplayName("Persistance PostgreSQL ged_verrou : checkOut, findForUpdate, heartbeat et checkIn")
    void verrouCheckOutHeartbeatAndCheckInWorkAgainstPostgres() throws InterruptedException {
        GedDocumentEntity doc = createEditableDocument();
        GedIdentityPort identityPort = mock(GedIdentityPort.class);
        GedActor alice = new GedActor("u-alice", "alice", "Alice N.", "default",
                Set.of("VIEW_DOCUMENT_GED", "ARCHIVE_DOCUMENT_GED"), Set.of(), Set.of("DG"));
        when(identityPort.requireCurrentActor()).thenReturn(alice);
        when(identityPort.hasPermission(anyString())).thenReturn(true);

        GedLockService lockService = buildLockService(identityPort);

        GedVerrouEntity lock = lockService.checkOut(doc.getId(), "127.0.0.1");
        assertThat(lock.getDocumentId()).isEqualTo(doc.getId());
        assertThat(verrouRepository.findForUpdate(doc.getId())).isPresent();

        Instant firstExpiry = lock.getExpireLe();
        Thread.sleep(25);
        GedVerrouEntity refreshed = lockService.heartbeat(doc.getId(), lock.getLockToken(), "127.0.0.1");
        assertThat(refreshed.getExpireLe()).isAfterOrEqualTo(firstExpiry);

        lockService.checkIn(doc.getId(), refreshed.getLockToken(), "Clôture session test", "127.0.0.1");
        assertThat(verrouRepository.findByDocumentId(doc.getId())).isEmpty();
    }

    @Test
    @DisplayName("La contrainte PostgreSQL uk_ged_verrou_token interdit deux verrous avec le même lock_token")
    void uniqueLockTokenConstraintIsEnforcedInPostgres() {
        GedDocumentEntity doc1 = createEditableDocument();
        GedDocumentEntity doc2 = createEditableDocument();
        String duplicateToken = "SHARED-" + UUID.randomUUID();
        Instant now = Instant.now();

        verrouRepository.saveAndFlush(GedVerrouEntity.builder()
                .documentId(doc1.getId())
                .lockToken(duplicateToken)
                .detenteurId("u1")
                .detenteurNom("User 1")
                .acquisLe(now)
                .expireLe(now.plusSeconds(600))
                .build());

        DataIntegrityViolationException ex = assertThrows(
                DataIntegrityViolationException.class,
                () -> verrouRepository.saveAndFlush(GedVerrouEntity.builder()
                        .documentId(doc2.getId())
                        .lockToken(duplicateToken)
                        .detenteurId("u2")
                        .detenteurNom("User 2")
                        .acquisLe(now)
                        .expireLe(now.plusSeconds(600))
                        .build())
        );
        assertThat(chainMessages(ex)).contains("uk_ged_verrou_token");
    }

    @Test
    @DisplayName("forceUnlock sous FORCE_UNLOCK_GED supprime le verrou et chaîne l'événement LOCK_FORCE_UNLOCKED en SHA-256")
    void forceUnlockPersistsAuditedEventWithSha256ChainInPostgres() {
        GedDocumentEntity doc = createEditableDocument();
        GedIdentityPort identityPort = mock(GedIdentityPort.class);
        GedActor alice = new GedActor("u-alice", "alice", "Alice N.", "default",
                Set.of("VIEW_DOCUMENT_GED", "ARCHIVE_DOCUMENT_GED"), Set.of(), Set.of("DG"));
        GedActor dg = new GedActor("u-dg", "dg", "Directeur Général", "default",
                Set.of("FORCE_UNLOCK_GED"), Set.of(), Set.of("DG"));

        GedLockService lockService = buildLockService(identityPort);

        when(identityPort.requireCurrentActor()).thenReturn(alice);
        lockService.checkOut(doc.getId(), "10.0.0.10");
        assertThat(verrouRepository.findByDocumentId(doc.getId())).isPresent();

        when(identityPort.requireCurrentActor()).thenReturn(dg);
        lockService.forceUnlock(doc.getId(), "Reprise urgente par le secrétariat général", "10.0.0.20");

        assertThat(verrouRepository.findByDocumentId(doc.getId())).isEmpty();
        List<GedAuditEvenementEntity> events = auditRepository
                .findByTenantIdAndDocumentIdOrderByHorodatageDesc(doc.getTenantId(), doc.getId(), org.springframework.data.domain.PageRequest.of(0, 10));
        assertThat(events).isNotEmpty();
        assertThat(events).extracting(GedAuditEvenementEntity::getAction)
                .contains("LOCK_ACQUIRED", "LOCK_FORCE_UNLOCKED");
        assertThat(events).allSatisfy(e -> assertThat(e.getHashChainage()).hasSize(64));
    }

    private GedLockService buildLockService(GedIdentityPort identityPort) {
        GedProperties props = new GedProperties();
        GedAuditChainService auditService = new GedAuditChainService(
                auditRepository, new PostgresGedAuditAnalyticsAdapter(auditRepository));
        GedDossierService dossierService = new GedDossierService(dossierRepository, identityPort, auditService, props);
        GedDirectoryPort directoryPort = mock(GedDirectoryPort.class);
        GedDistributedLockPort noOpLock = new GedDistributedLockPort() {
            @Override
            public boolean tryAcquire(UUID documentId, String lockToken, Duration ttl) {
                return true;
            }

            @Override
            public boolean refresh(UUID documentId, String lockToken, Duration ttl) {
                return true;
            }

            @Override
            public boolean release(UUID documentId, String lockToken) {
                return true;
            }

            @Override
            public void forceRelease(UUID documentId) {
                // no-op
            }
        };
        return new GedLockService(
                verrouRepository, documentRepository, dossierService, aclRepository,
                new GedAclEvaluator(directoryPort), identityPort, auditService, noOpLock, props
        );
    }

    private GedDocumentEntity createEditableDocument() {
        GedTypeDocumentEntity type = typeRepository.saveAndFlush(GedTypeDocumentEntity.builder()
                .id(UUID.randomUUID())
                .code("IT_LOCK_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .libelle("Type Test Verrou")
                .famille("COURRIER")
                .patternChrono("{TYPE}/{AAAA}/{SEQ:04d}")
                .confidentialiteDefaut(ConfidentialityLevel.PUBLIC_INTERNE)
                .duaAnnees(5)
                .sortFinal(DocumentRetentionDisposition.CONSERVATION_DEFINITIVE)
                .creeLe(Instant.now())
                .build());

        String chrono = new GedChronoService(compteurRepository)
                .nextChrono("default", type, "DG", LocalDate.of(2026, 12, 8));

        return documentRepository.saveAndFlush(GedDocumentEntity.builder()
                .id(UUID.randomUUID())
                .tenantId("default")
                .numeroChrono(chrono)
                .titre("Document verrou test")
                .typeDocument(type)
                .statutCycleVie(DocumentLifecycleStatus.BROUILLON)
                .niveauConfidentialite(ConfidentialityLevel.PUBLIC_INTERNE)
                .uniteEmettriceCode("DG")
                .auteurId("u-alice")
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
