package com.sodepa.erp.ged;

import com.sodepa.erp.ged.core.application.GedAclEvaluator;
import com.sodepa.erp.ged.core.application.GedAuditChainService;
import com.sodepa.erp.ged.core.application.GedChronoService;
import com.sodepa.erp.ged.core.application.GedDocumentCoreService;
import com.sodepa.erp.ged.core.application.GedDossierService;
import com.sodepa.erp.ged.core.application.GedMetadataSchemaValidator;
import com.sodepa.erp.ged.core.application.GedPdfWatermarkService;
import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.courrier.application.GecBordereauService;
import com.sodepa.erp.ged.core.courrier.application.GecCorrespondantService;
import com.sodepa.erp.ged.core.courrier.application.GecCourrierReferentielSeeder;
import com.sodepa.erp.ged.core.courrier.application.GecCourrierService;
import com.sodepa.erp.ged.core.courrier.application.GecCourrierSlaScheduler;
import com.sodepa.erp.ged.core.courrier.application.GecImputationService;
import com.sodepa.erp.ged.core.courrier.application.GecKpiService;
import com.sodepa.erp.ged.core.courrier.application.GecPdfGeneratorService;
import com.sodepa.erp.ged.core.courrier.application.GecSupport;
import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecCourrierEntity;
import com.sodepa.erp.ged.core.courrier.infrastructure.repo.GecBordereauCourrierRepository;
import com.sodepa.erp.ged.core.courrier.infrastructure.repo.GecBordereauRepository;
import com.sodepa.erp.ged.core.courrier.infrastructure.repo.GecCorrespondantRepository;
import com.sodepa.erp.ged.core.courrier.infrastructure.repo.GecCourrierRepository;
import com.sodepa.erp.ged.core.courrier.infrastructure.repo.GecImputationRepository;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.BordereauResponse;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.CorrespondantResponse;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.CourrierDetailResponse;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.CourrierKpiDashboardResponse;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.CreateCorrespondantRequest;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.CreateImputationRequest;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.GecBannetteType;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.GenerateBordereauRequest;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.ImputationNodeResponse;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.CourrierSens;
import com.sodepa.erp.ged.core.domain.GedAccessDeniedException;
import com.sodepa.erp.ged.core.domain.GedAclTargetType;
import com.sodepa.erp.ged.core.domain.ImputationActionType;
import com.sodepa.erp.ged.core.infrastructure.analytics.PostgresGedAuditAnalyticsAdapter;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAclEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedTypeDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAclRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAuditEvenementRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedChronoCompteurRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentLienRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentVersionRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDossierRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedTypeDocumentRepository;
import com.sodepa.erp.ged.core.spi.GedBinaryStoragePort;
import com.sodepa.erp.ged.core.spi.GedDirectoryPort;
import com.sodepa.erp.ged.core.spi.GedDirectoryPort.GedOrgPoste;
import com.sodepa.erp.ged.core.spi.GedDirectoryPort.GedOrgUnit;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import com.sodepa.erp.ged.core.spi.GedNotificationPort;
import com.sodepa.erp.ged.core.spi.GedNotificationPort.GedNotificationCommand;
import com.sodepa.erp.support.PostgresIntegrationTest;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("Intégration PostgreSQL Lot 4 : GEC Courrier, Imputations arborescentes ACL, Bordereau PDF, SLA & Contraintes SQL")
class GedLot4PostgresIntegrationTest extends PostgresIntegrationTest {

    @Autowired private GedTypeDocumentRepository typeRepository;
    @Autowired private GedChronoCompteurRepository compteurRepository;
    @Autowired private GedDocumentRepository documentRepository;
    @Autowired private GedDocumentVersionRepository versionRepository;
    @Autowired private GedDocumentLienRepository lienRepository;
    @Autowired private GedDossierRepository dossierRepository;
    @Autowired private GedAclRepository aclRepository;
    @Autowired private GedAuditEvenementRepository auditRepository;
    @Autowired private GecCorrespondantRepository correspondantRepository;
    @Autowired private GecCourrierRepository courrierRepository;
    @Autowired private GecImputationRepository imputationRepository;
    @Autowired private GecBordereauRepository bordereauRepository;
    @Autowired private GecBordereauCourrierRepository bordereauCourrierRepository;

    @Test
    @DisplayName("Parcours réel PostgreSQL 15 : seeder GEC, courrier arrivée+annexe, arbre DG->DAF->SERV_ACHATS, réponse départ, bordereau PDF, SLA & KPIs")
    void fullLot4GecLifecyclePersistsInRealPostgres() throws Exception {
        GedProperties props = new GedProperties();
        GecCourrierReferentielSeeder seeder = new GecCourrierReferentielSeeder(typeRepository, dossierRepository, props);
        seeder.run();
        seeder.run(); // Idempotence stricte

        assertThat(typeRepository.findByCodeIgnoreCase("COURRIER_ARRIVEE")).isPresent();
        assertThat(typeRepository.findByCodeIgnoreCase("COURRIER_DEPART")).isPresent();
        assertThat(typeRepository.findByCodeIgnoreCase("COURRIER_INTERNE")).isPresent();
        assertThat(typeRepository.findByCodeIgnoreCase("BORDEREAU_TRANS")).isPresent();
        assertThat(dossierRepository.findByTenantIdAndCodeIgnoreCase("default", "COURRIER")).isPresent();

        AtomicReference<GedActor> actorRef = new AtomicReference<>();
        GedIdentityPort identityPort = new GedIdentityPort() {
            @Override public Optional<GedActor> getCurrentActor() { return Optional.ofNullable(actorRef.get()); }
            @Override public GedActor requireCurrentActor() {
                GedActor a = actorRef.get();
                if (a == null) throw new GedAccessDeniedException("Unauthenticated");
                return a;
            }
            @Override public void requirePermission(String code) {
                if (!hasPermission(code)) throw new GedAccessDeniedException("Missing " + code);
            }
            @Override public boolean hasPermission(String code) {
                GedActor a = actorRef.get();
                return a != null && a.permissions().contains(code);
            }
        };

        GedDirectoryPort directoryPort = mock(GedDirectoryPort.class);
        when(directoryPort.findAncestorUnitCodes(anyString())).thenReturn(List.of());
        when(directoryPort.findAncestorUnitCodes("SERV_COURRIER")).thenReturn(List.of("DG"));
        when(directoryPort.findAncestorUnitCodes("DAF")).thenReturn(List.of("DG"));
        when(directoryPort.findAncestorUnitCodes("SERV_ACHATS")).thenReturn(List.of("DAF", "DG"));
        when(directoryPort.findUnitByCode("DG")).thenReturn(Optional.of(
                new GedOrgUnit(UUID.randomUUID(), "DG", "Direction Générale", "/DG", null, true)));
        when(directoryPort.findUnitByCode("DAF")).thenReturn(Optional.of(
                new GedOrgUnit(UUID.randomUUID(), "DAF", "Direction Financière", "/DG/DAF", "DG", true)));
        when(directoryPort.findUnitByCode("SERV_ACHATS")).thenReturn(Optional.of(
                new GedOrgUnit(UUID.randomUUID(), "SERV_ACHATS", "Service Achats", "/DG/DAF/SERV_ACHATS", "DAF", true)));
        when(directoryPort.findPosteByCode("POSTE_DIRECTEUR_DAF")).thenReturn(Optional.of(
                new GedOrgPoste(UUID.randomUUID(), "POSTE_DIRECTEUR_DAF", "Directeur DAF", "DAF", "POSTE_DG", true)));

        Map<String, byte[]> binaryStore = new HashMap<>();
        Map<UUID, byte[]> bytesByDocId = new HashMap<>();
        GedBinaryStoragePort storagePort = new GedBinaryStoragePort() {
            @Override
            public GedStoredObject storeWorkingVersion(String b, String k, InputStream in, long l, String ct) {
                try {
                    byte[] bytes = in.readAllBytes();
                    binaryStore.put(b + "|" + k, bytes);
                    String[] parts = k.split("/");
                    if (parts.length >= 4) {
                        bytesByDocId.put(UUID.fromString(parts[3]), bytes);
                    }
                    String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
                    return new GedStoredObject(b, k, "pg-v1", sha, bytes.length, false);
                } catch (Exception ex) {
                    throw new IllegalStateException(ex);
                }
            }
            @Override public GedStoredObject archiveWithWormLock(String b, String k, InputStream in, long l, String ct, LocalDate r) {
                return storeWorkingVersion(b, k, in, l, ct);
            }
            @Override public InputStream openStream(String b, String k, String v) {
                return new ByteArrayInputStream(binaryStore.get(b + "|" + k));
            }
            @Override public void setLegalHold(String b, String k, String v, boolean e) {}
            @Override public void deleteObjectIfUnlocked(String b, String k, String v) {}
        };

        List<GedNotificationCommand> notifications = new ArrayList<>();
        GedNotificationPort notificationPort = notifications::add;
        PostgresGedAuditAnalyticsAdapter analyticsAdapter = new PostgresGedAuditAnalyticsAdapter(auditRepository);

        GedChronoService chronoService = new GedChronoService(compteurRepository);
        GedAuditChainService auditChainService = new GedAuditChainService(auditRepository, analyticsAdapter);
        GedAclEvaluator aclEvaluator = new GedAclEvaluator(directoryPort);
        GedDossierService dossierService = new GedDossierService(dossierRepository, identityPort, auditChainService, props);
        GedDocumentCoreService coreService = new GedDocumentCoreService(
                documentRepository, versionRepository, lienRepository, typeRepository, dossierRepository, aclRepository,
                dossierService, storagePort, identityPort, new GedMetadataSchemaValidator(),
                chronoService, aclEvaluator, auditChainService, props, new GedPdfWatermarkService()
        );

        GecSupport support = new GecSupport(props, directoryPort, aclRepository, analyticsAdapter, notificationPort);
        GecCorrespondantService corrService = new GecCorrespondantService(correspondantRepository, identityPort, auditChainService, support);
        GecImputationService impService = new GecImputationService(courrierRepository, imputationRepository, lienRepository, coreService, identityPort, auditChainService, support);
        GecCourrierService courrierService = new GecCourrierService(courrierRepository, correspondantRepository, imputationRepository, dossierRepository, lienRepository, coreService, identityPort, auditChainService, props, support);
        GecPdfGeneratorService pdfService = new GecPdfGeneratorService();
        GecBordereauService bordereauService = new GecBordereauService(bordereauRepository, bordereauCourrierRepository, courrierRepository, typeRepository, dossierRepository, documentRepository, chronoService, coreService, pdfService, identityPort, auditChainService, props, support);
        GecCourrierSlaScheduler slaScheduler = new GecCourrierSlaScheduler(courrierRepository, imputationRepository, props, support);
        GecKpiService kpiService = new GecKpiService(courrierRepository, imputationRepository, coreService, analyticsAdapter, identityPort, support);

        // Agent courrier
        actorRef.set(new GedActor("11111111-1111-1111-1111-111111111111", "agent.gec", "Agent Courrier", "default",
                Set.of("VIEW_DOCUMENT_GED", "MANAGE_GEC_COURRIER"), Set.of(), Set.of("SERV_COURRIER")));

        CorrespondantResponse corresp = corrService.create(
                new CreateCorrespondantRequest("ADMINISTRATION", "MINEPIA — Direction Générale", "Secrétariat", "sg@minepia.cm", null, "Yaoundé"),
                "127.0.0.1");

        LocalDate today = LocalDate.now();
        CourrierDetailResponse arrivee = courrierService.enregistrerCourrier(
                new GecCourrierService.RegisterCourrierCommand(
                        CourrierSens.ARRIVEE, "Demande bilan abattoirs 2026", "Transmission MINEPIA",
                        null, corresp.id(), "SERV_COURRIER", null, "PHYSIQUE", "URGENTE",
                        ConfidentialityLevel.RESTREINT_UNITE, "MINEPIA-2026-09", today.minusDays(1), today, today.plusDays(1),
                        null, true, false, "arrivee-minepia.pdf", createPdf("MINEPIA"),
                        List.of(new GecCourrierService.AnnexUpload("annexe-pg.pdf", createPdf("ANNEXE")))
                ), "127.0.0.1");
        assertThat(arrivee.annexes()).hasSize(1);

        // Unité tierce isolée (DRH) bloquée
        actorRef.set(new GedActor("22222222-2222-2222-2222-222222222222", "drh.sodepa", "DRH", "default",
                Set.of("VIEW_DOCUMENT_GED", "IMPUTER_COURRIER_GEC"), Set.of(), Set.of("SD_RH")));
        assertThat(courrierService.listByBannette(GecBannetteType.TOUS, null, null).items()).isEmpty();
        assertThrows(GedAccessDeniedException.class, () -> courrierService.getDetail(arrivee.courrier().id(), "127.0.0.1"));

        // DG impute vers DAF -> DAF sous-impute vers SERV_ACHATS
        actorRef.set(new GedActor("33333333-3333-3333-3333-333333333333", "dg.sodepa", "DG", "default",
                Set.of("VIEW_DOCUMENT_GED", "MANAGE_GEC_COURRIER", "IMPUTER_COURRIER_GEC"), Set.of("POSTE_DG"), Set.of("DG")));
        ImputationNodeResponse rootImp = impService.imputer(arrivee.courrier().id(),
                new CreateImputationRequest(null, "DAF", "POSTE_DIRECTEUR_DAF", ImputationActionType.POUR_ACTION, "Traiter en urgence", today.plusDays(1)),
                "127.0.0.1");

        // Vérifie la persistance réelle ACL dans ged_acl sur le document principal et son annexe
        List<GedAclEntity> aclsOnDoc = aclRepository.findByCibleTypeAndCibleId(GedAclTargetType.DOCUMENT, arrivee.courrier().documentId());
        assertThat(aclsOnDoc).anyMatch(a -> "DAF".equals(a.getPrincipalId()));
        List<GedAclEntity> aclsOnAnnex = aclRepository.findByCibleTypeAndCibleId(GedAclTargetType.DOCUMENT, arrivee.annexes().getFirst().documentId());
        assertThat(aclsOnAnnex).anyMatch(a -> "DAF".equals(a.getPrincipalId()));

        actorRef.set(new GedActor("44444444-4444-4444-4444-444444444444", "daf.sodepa", "DAF", "default",
                Set.of("VIEW_DOCUMENT_GED", "IMPUTER_COURRIER_GEC"), Set.of("POSTE_DIRECTEUR_DAF"), Set.of("DAF")));
        ImputationNodeResponse childImp = impService.imputer(arrivee.courrier().id(),
                new CreateImputationRequest(rootImp.id(), "SERV_ACHATS", null, ImputationActionType.POUR_AVIS, "Fournir état achats", today.plusDays(1)),
                "127.0.0.1");
        assertThat(childImp.parentImputationId()).isEqualTo(rootImp.id());

        actorRef.set(new GedActor("55555555-5555-5555-5555-555555555555", "chef.achats", "Chef Achats", "default",
                Set.of("VIEW_DOCUMENT_GED"), Set.of(), Set.of("SERV_ACHATS")));
        assertThat(courrierService.listByBannette(GecBannetteType.MES_IMPUTATIONS, null, null).items()).hasSize(1);
        impService.updateStatut(arrivee.courrier().id(), childImp.id(), "TRAITEE", "127.0.0.1");

        // DG crée la réponse Départ liée + génération bordereau A4
        actorRef.set(new GedActor("33333333-3333-3333-3333-333333333333", "dg.sodepa", "DG", "default",
                Set.of("VIEW_DOCUMENT_GED", "MANAGE_GEC_COURRIER", "IMPUTER_COURRIER_GEC"), Set.of("POSTE_DG"), Set.of("DG")));
        CourrierDetailResponse depart = courrierService.creerReponse(
                arrivee.courrier().id(),
                new GecCourrierService.RegisterCourrierCommand(
                        CourrierSens.DEPART, "Réponse SODEPA au MINEPIA — Bilan 2026", "Réponse officielle",
                        null, corresp.id(), "DG", null, "PHYSIQUE", "NORMALE", ConfidentialityLevel.RESTREINT_UNITE,
                        null, today, today, today.plusDays(4), arrivee.courrier().id(), true, false,
                        "reponse-minepia.pdf", createPdf("REPONSE_MINEPIA"), List.of()
                ), "127.0.0.1");
        assertThat(depart.courrier().courrierLieId()).isEqualTo(arrivee.courrier().id());

        BordereauResponse bordereau = bordereauService.generateBordereau(
                new GenerateBordereauRequest("INTERNE", "DAF", List.of(arrivee.courrier().id(), depart.courrier().id())),
                "127.0.0.1");
        assertThat(bordereau.numeroBordereau()).startsWith("BT/");
        try (PDDocument pdf = Loader.loadPDF(bytesByDocId.get(bordereau.documentPdfId()))) {
            String text = new PDFTextStripper().getText(pdf);
            assertThat(text).contains(bordereau.numeroBordereau());
        }

        // SLA + KPI fallback PostgreSQL
        notifications.clear();
        assertThat(slaScheduler.evaluateOpenCourrierSla(today)).isGreaterThanOrEqualTo(1);
        assertThat(notifications).anyMatch(n -> "GEC_SLA_WARNING".equals(n.eventType()));

        CourrierKpiDashboardResponse kpis = kpiService.getDashboard(null, 50);
        assertThat(kpis.analyticsSource()).isEqualTo("POSTGRES_FALLBACK");
        assertThat(kpis.totalCourriers()).isEqualTo(2);
    }

    @Test
    @DisplayName("PostgreSQL 15 rejette les violations d'unicité uk_gec_courrier_registre")
    void sqlUniqueConstraintsRejectDuplicateRegistreNumber() throws Exception {
        GedProperties props = new GedProperties();
        GecCourrierReferentielSeeder seeder = new GecCourrierReferentielSeeder(typeRepository, dossierRepository, props);
        seeder.run();
        GedTypeDocumentEntity arriveeType = typeRepository.findByCodeIgnoreCase("COURRIER_ARRIVEE").orElseThrow();

        var doc1 = documentRepository.save(com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity.builder()
                .id(UUID.randomUUID()).tenantId("default").numeroChrono("CA-PG-UNIQ-1")
                .titre("Doc 1").typeDocument(arriveeType).statutCycleVie(com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus.BROUILLON)
                .niveauConfidentialite(ConfidentialityLevel.RESTREINT_UNITE).uniteEmettriceCode("SERV_COURRIER")
                .auteurId("u1").creeLe(java.time.Instant.now()).build());
        var doc2 = documentRepository.save(com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity.builder()
                .id(UUID.randomUUID()).tenantId("default").numeroChrono("CA-PG-UNIQ-2")
                .titre("Doc 2").typeDocument(arriveeType).statutCycleVie(com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus.BROUILLON)
                .niveauConfidentialite(ConfidentialityLevel.RESTREINT_UNITE).uniteEmettriceCode("SERV_COURRIER")
                .auteurId("u1").creeLe(java.time.Instant.now()).build());

        courrierRepository.saveAndFlush(GecCourrierEntity.builder()
                .id(UUID.randomUUID()).document(doc1).sens(CourrierSens.ARRIVEE)
                .numeroRegistre("CA-DUPLICATE-001").canal("PHYSIQUE").priorite("NORMALE")
                .dateCourrier(LocalDate.now()).dateReceptionEnvoi(LocalDate.now()).statutTraitement("ENREGISTRE").build());

        GecCourrierEntity dup = GecCourrierEntity.builder()
                .id(UUID.randomUUID()).document(doc2).sens(CourrierSens.ARRIVEE)
                .numeroRegistre("CA-DUPLICATE-001").canal("PHYSIQUE").priorite("NORMALE")
                .dateCourrier(LocalDate.now()).dateReceptionEnvoi(LocalDate.now()).statutTraitement("ENREGISTRE").build();

        DataIntegrityViolationException ex = assertThrows(
                DataIntegrityViolationException.class, () -> courrierRepository.saveAndFlush(dup));
        assertThat(ex.getMostSpecificCause().getMessage()).containsIgnoringCase("uk_gec_courrier_registre");
    }

    private static byte[] createPdf(String content) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 11);
                cs.newLineAtOffset(50, 700);
                cs.showText(content);
                cs.endText();
            }
            doc.save(out);
            return out.toByteArray();
        }
    }
}
