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
import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecBordereauCourrierEntity;
import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecBordereauEntity;
import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecCorrespondantEntity;
import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecCourrierEntity;
import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecImputationEntity;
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
import com.sodepa.erp.ged.core.courrier.presentation.rest.GecBordereauController;
import com.sodepa.erp.ged.core.courrier.presentation.rest.GecCorrespondantController;
import com.sodepa.erp.ged.core.courrier.presentation.rest.GecCourrierController;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.CourrierSens;
import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;
import com.sodepa.erp.ged.core.domain.DocumentRetentionDisposition;
import com.sodepa.erp.ged.core.domain.GedAccessDeniedException;
import com.sodepa.erp.ged.core.domain.GedAclTargetType;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.domain.ImputationActionType;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAclEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAuditEvenementEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedChronoCompteurEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentLienEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentVersionEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDossierEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedTypeDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAclRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAuditEvenementRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedChronoCompteurRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentLienRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentVersionRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDossierRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedTypeDocumentRepository;
import com.sodepa.erp.ged.core.spi.GedAuditAnalyticsPort;
import com.sodepa.erp.ged.core.spi.GedBinaryStoragePort;
import com.sodepa.erp.ged.core.spi.GedDirectoryPort;
import com.sodepa.erp.ged.core.spi.GedDirectoryPort.GedOrgPoste;
import com.sodepa.erp.ged.core.spi.GedDirectoryPort.GedOrgUnit;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import com.sodepa.erp.ged.core.spi.GedNotificationPort;
import com.sodepa.erp.ged.core.spi.GedNotificationPort.GedNotificationCommand;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mock.web.MockHttpServletRequest;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("GED Lot 4 — Service Courrier GEC, Imputations arborescentes, Bordereaux PDF/QR, SLA & Feature Flag")
class GedLot4CourrierGecTest {

    @Test
    @DisplayName("Activation conditionnelle : ged.courrier.enabled=false exclut tous les beans, seeders et contrôleurs GEC")
    void whenCourrierDisabled_noGecBeansAreRegistered() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withBean(GedProperties.class, GedProperties::new)
                .withBean(GedDirectoryPort.class, () -> mock(GedDirectoryPort.class))
                .withBean(GedIdentityPort.class, () -> mock(GedIdentityPort.class))
                .withBean(GedAuditAnalyticsPort.class, () -> mock(GedAuditAnalyticsPort.class))
                .withBean(GedNotificationPort.class, () -> mock(GedNotificationPort.class))
                .withBean(GedDocumentCoreService.class, () -> mock(GedDocumentCoreService.class))
                .withBean(GedChronoService.class, () -> mock(GedChronoService.class))
                .withBean(GedAuditChainService.class, () -> mock(GedAuditChainService.class))
                .withBean(GedTypeDocumentRepository.class, () -> mock(GedTypeDocumentRepository.class))
                .withBean(GedDossierRepository.class, () -> mock(GedDossierRepository.class))
                .withBean(GedDocumentRepository.class, () -> mock(GedDocumentRepository.class))
                .withBean(GedDocumentLienRepository.class, () -> mock(GedDocumentLienRepository.class))
                .withBean(GedAclRepository.class, () -> mock(GedAclRepository.class))
                .withBean(GecCorrespondantRepository.class, () -> mock(GecCorrespondantRepository.class))
                .withBean(GecCourrierRepository.class, () -> mock(GecCourrierRepository.class))
                .withBean(GecImputationRepository.class, () -> mock(GecImputationRepository.class))
                .withBean(GecBordereauRepository.class, () -> mock(GecBordereauRepository.class))
                .withBean(GecBordereauCourrierRepository.class, () -> mock(GecBordereauCourrierRepository.class))
                .withUserConfiguration(
                        GecCourrierReferentielSeeder.class,
                        GecSupport.class,
                        GecCorrespondantService.class,
                        GecCourrierService.class,
                        GecImputationService.class,
                        GecPdfGeneratorService.class,
                        GecBordereauService.class,
                        GecCourrierSlaScheduler.class,
                        GecKpiService.class,
                        GecCorrespondantController.class,
                        GecCourrierController.class,
                        GecBordereauController.class
                );

        runner.withPropertyValues("ged.courrier.enabled=false").run(ctx -> {
            assertThat(ctx).doesNotHaveBean(GecCourrierReferentielSeeder.class);
            assertThat(ctx).doesNotHaveBean(GecCourrierService.class);
            assertThat(ctx).doesNotHaveBean(GecImputationService.class);
            assertThat(ctx).doesNotHaveBean(GecBordereauService.class);
            assertThat(ctx).doesNotHaveBean(GecCourrierSlaScheduler.class);
            assertThat(ctx).doesNotHaveBean(GecCorrespondantController.class);
            assertThat(ctx).doesNotHaveBean(GecCourrierController.class);
            assertThat(ctx).doesNotHaveBean(GecBordereauController.class);
        });

        runner.withPropertyValues("ged.courrier.enabled=true").run(ctx -> {
            assertThat(ctx).hasSingleBean(GecCourrierReferentielSeeder.class);
            assertThat(ctx).hasSingleBean(GecCourrierService.class);
            assertThat(ctx).hasSingleBean(GecImputationService.class);
            assertThat(ctx).hasSingleBean(GecBordereauService.class);
            assertThat(ctx).hasSingleBean(GecCourrierSlaScheduler.class);
            assertThat(ctx).hasSingleBean(GecCorrespondantController.class);
            assertThat(ctx).hasSingleBean(GecCourrierController.class);
            assertThat(ctx).hasSingleBean(GecBordereauController.class);
        });
    }

    @Test
    @DisplayName("Parcours complet GEC : correspondants, arrivée+annexe, ACL strictes, arbre d'imputations, réponse liée, bordereau OpenPDF/QR, SLA & KPI")
    void endToEndGecWorkflow_imputationTree_acl_bordereauQr_sla_kpis() throws Exception {
        Fixture f = new Fixture();

        // Seeder GEC idempotent
        f.seeder.run();
        f.seeder.run();
        assertThat(f.types.values().stream().map(GedTypeDocumentEntity::getCode))
                .contains("COURRIER_ARRIVEE", "COURRIER_DEPART", "COURRIER_INTERNE", "BORDEREAU_TRANS");

        // 1. Agent Courrier crée un correspondant puis enregistre un courrier Arrivée + annexe
        f.setActor(new GedActor(
                "user-courrier", "agent.courrier", "Agent Courrier", "default",
                Set.of("VIEW_DOCUMENT_GED", "MANAGE_GEC_COURRIER"),
                Set.of("POSTE_CHEF_COURRIER"), Set.of("SERV_COURRIER")));

        CorrespondantResponse corresp = f.correspondantService.create(
                new CreateCorrespondantRequest(
                        "ADMINISTRATION", "MINFI — Direction Générale du Budget",
                        "M. le Directeur", "contact@minfi.cm", "+237222000111", "Yaoundé"
                ), "10.10.1.10");
        assertThat(corresp.raisonSociale()).contains("MINFI");

        byte[] mainPdf = minimalPdf("%PDF-MINFI-OBJET");
        byte[] annexPdf = minimalPdf("%PDF-ANNEXE-SPEC");
        LocalDate today = LocalDate.now();
        CourrierDetailResponse arrivee = f.courrierService.enregistrerCourrier(
                new GecCourrierService.RegisterCourrierCommand(
                        CourrierSens.ARRIVEE,
                        "Notification dotation subvention d'équilibre 2026",
                        "Courrier officiel MINFI",
                        null,
                        corresp.id(),
                        "SERV_COURRIER",
                        null,
                        "PHYSIQUE",
                        "URGENTE",
                        ConfidentialityLevel.RESTREINT_UNITE,
                        "EXT-MINFI-2026-88",
                        today.minusDays(1),
                        today,
                        today.plusDays(2), // Fenêtre J-2 pour alerte SLA
                        null,
                        true,
                        false,
                        "missive-minfi.pdf",
                        mainPdf,
                        List.of(new GecCourrierService.AnnexUpload("annexe-budget.pdf", annexPdf))
                ),
                "10.10.1.10"
        );

        assertThat(arrivee.courrier().numeroRegistre()).startsWith("CA/");
        assertThat(arrivee.annexes()).hasSize(1);
        assertThat(f.courrierService.listByBannette(GecBannetteType.A_IMPUTER, null, null)
                .compteurs().get(GecBannetteType.A_IMPUTER)).isEqualTo(1L);

        // 2. Étiquette QR 100x50 mm OpenPDF lisible par PDFBox
        MockHttpServletRequest httpReq = new MockHttpServletRequest();
        httpReq.setRemoteAddr("10.10.1.10");
        byte[] labelBytes = f.courrierController.downloadEtiquettePdf(arrivee.courrier().id(), httpReq).getBody();
        assertThat(labelBytes).isNotNull();
        try (PDDocument labelPdf = Loader.loadPDF(labelBytes)) {
            assertThat(labelPdf.getNumberOfPages()).isEqualTo(1);
            String labelText = new PDFTextStripper().getText(labelPdf);
            assertThat(labelText).contains(arrivee.courrier().numeroRegistre());
            assertThat(labelText).contains("URGENTE");
        }

        // 3. Cloisonnement ACL : une unité non destinataire (DT) ne voit RIEN dans les bannettes et est bloquée en lecture directe
        GedActor dtActor = new GedActor(
                "user-dt", "dir.technique", "Directeur Technique", "default",
                Set.of("VIEW_DOCUMENT_GED", "IMPUTER_COURRIER_GEC"),
                Set.of("POSTE_DT"), Set.of("DT"));
        f.setActor(dtActor);
        var dtTray = f.courrierService.listByBannette(GecBannetteType.TOUS, null, null);
        assertThat(dtTray.items()).isEmpty();
        assertThat(dtTray.compteurs().get(GecBannetteType.TOUS)).isZero();
        assertThrows(GedAccessDeniedException.class,
                () -> f.courrierService.getDetail(arrivee.courrier().id(), "10.10.1.20"));

        // 4. DG (unité parente de SERV_COURRIER via organigramme) voit le courrier et impute vers DAF
        GedActor dgActor = new GedActor(
                "user-dg", "dg.sodepa", "Directeur Général", "default",
                Set.of("VIEW_DOCUMENT_GED", "MANAGE_GEC_COURRIER", "IMPUTER_COURRIER_GEC"),
                Set.of("POSTE_DG"), Set.of("DG"));
        f.setActor(dgActor);

        ImputationNodeResponse impDaf = f.imputationService.imputer(
                arrivee.courrier().id(),
                new CreateImputationRequest(
                        null, "DAF", "POSTE_DIRECTEUR_DAF",
                        ImputationActionType.POUR_ACTION,
                        "Analyser la dotation et préparer projet de réponse sous 48h.",
                        today.plusDays(2)
                ),
                "10.10.1.5"
        );
        assertThat(impDaf.uniteDestinataireCode()).isEqualTo("DAF");

        // Rejet fail-closed si unité inexistante ou poste appartenant à une autre unité
        assertThrows(GedValidationException.class, () -> f.imputationService.imputer(
                arrivee.courrier().id(),
                new CreateImputationRequest(null, "UNITE_INCONNUE", null, ImputationActionType.POUR_AVIS, "Test", null),
                "10.10.1.5"
        ));
        assertThrows(GedValidationException.class, () -> f.imputationService.imputer(
                arrivee.courrier().id(),
                new CreateImputationRequest(null, "DAF", "POSTE_DT", ImputationActionType.POUR_AVIS, "Mismatch", null),
                "10.10.1.5"
        ));

        // 5. DAF reçoit l'accès automatique sur le courrier + annexe, sous-impute à SERV_ACHATS, et met à jour son statut
        GedActor dafActor = new GedActor(
                "user-daf", "daf.sodepa", "Directeur DAF", "default",
                Set.of("VIEW_DOCUMENT_GED", "IMPUTER_COURRIER_GEC"),
                Set.of("POSTE_DIRECTEUR_DAF"), Set.of("DAF"));
        f.setActor(dafActor);
        assertThat(f.courrierService.listByBannette(GecBannetteType.MES_IMPUTATIONS, null, null).items())
                .hasSize(1);

        ImputationNodeResponse subImpAchats = f.imputationService.imputer(
                arrivee.courrier().id(),
                new CreateImputationRequest(
                        impDaf.id(), "SERV_ACHATS", null,
                        ImputationActionType.POUR_AVIS,
                        "Vérifier engagements liés.",
                        today.plusDays(1)
                ),
                "10.10.1.30"
        );
        assertThat(subImpAchats.parentImputationId()).isEqualTo(impDaf.id());

        // DT sans lien reste toujours bloqué en annulation d'imputation
        f.setActor(dtActor);
        assertThrows(GedAccessDeniedException.class,
                () -> f.imputationService.updateStatut(arrivee.courrier().id(), impDaf.id(), "ANNULEE", "10.10.1.20"));

        f.setActor(dgActor);
        CourrierDetailResponse treeCheck = f.courrierService.getDetail(arrivee.courrier().id(), "10.10.1.5");
        assertThat(treeCheck.imputations()).hasSize(1);
        assertThat(treeCheck.imputations().getFirst().sousImputations()).hasSize(1);
        assertThat(treeCheck.imputations().getFirst().sousImputations().getFirst().uniteDestinataireCode())
                .isEqualTo("SERV_ACHATS");

        // 6. Réponse Courrier Départ liée Arrivée <-> Départ + Bordereau de transmission OpenPDF A4
        CourrierDetailResponse depart = f.courrierService.creerReponse(
                arrivee.courrier().id(),
                new GecCourrierService.RegisterCourrierCommand(
                        CourrierSens.DEPART,
                        "Réponse SODEPA à MINFI — Plan d'emploi subvention 2026",
                        "Projet validé par DAF",
                        null,
                        corresp.id(),
                        "DAF",
                        null,
                        "EMAIL",
                        "URGENTE",
                        ConfidentialityLevel.RESTREINT_UNITE,
                        null,
                        today,
                        today,
                        today.plusDays(3),
                        arrivee.courrier().id(),
                        true,
                        true,
                        "reponse-minfi.pdf",
                        minimalPdf("%PDF-REPONSE-SODEPA"),
                        List.of()
                ),
                "10.10.1.5"
        );
        assertThat(depart.courrier().courrierLieId()).isEqualTo(arrivee.courrier().id());
        assertThat(depart.courrierLie()).isNotNull();
        assertThat(depart.courrierLie().id()).isEqualTo(arrivee.courrier().id());

        BordereauResponse bordereau = f.bordereauService.generateBordereau(
                new GenerateBordereauRequest("INTERNE", "DAF", List.of(arrivee.courrier().id(), depart.courrier().id())),
                "10.10.1.10"
        );
        assertThat(bordereau.numeroBordereau()).startsWith("BT/");
        assertThat(bordereau.courriers()).hasSize(2);
        byte[] bordereauPdfBytes = f.storedBytesByDocId.get(bordereau.documentPdfId());
        assertThat(bordereauPdfBytes).isNotNull();
        try (PDDocument pdfDoc = Loader.loadPDF(bordereauPdfBytes)) {
            assertThat(pdfDoc.getNumberOfPages()).isEqualTo(1);
            String text = new PDFTextStripper().getText(pdfDoc);
            assertThat(text).contains(bordereau.numeroBordereau());
            assertThat(text).contains(arrivee.courrier().numeroRegistre());
            assertThat(text).contains(depart.courrier().numeroRegistre());
        }

        // 7. SLA Scheduler J-2 warning et alerte retard (avec date dans le futur)
        f.notifications.clear();
        int warnCount = f.slaScheduler.evaluateOpenCourrierSla(today);
        assertThat(warnCount).isGreaterThanOrEqualTo(1);
        assertThat(f.notifications).anySatisfy(n -> {
            assertThat(n.eventType()).isEqualTo("GEC_SLA_WARNING");
            assertThat(n.idempotencyKey()).startsWith("SLA-WARN:");
            assertThat(n.recipientUserId()).isNull();
        });

        f.notifications.clear();
        int overdueCount = f.slaScheduler.evaluateOpenCourrierSla(today.plusDays(10));
        assertThat(overdueCount).isGreaterThanOrEqualTo(2);
        assertThat(f.notifications).anySatisfy(n -> assertThat(n.eventType()).isEqualTo("GEC_SLA_OVERDUE"));

        // 8. KPIs : bascule POSTGRES_FALLBACK par défaut, puis CLICKHOUSE quand alimenté
        CourrierKpiDashboardResponse fallbackKpi = f.kpiService.getDashboard(null, 50);
        assertThat(fallbackKpi.analyticsSource()).isEqualTo("POSTGRES_FALLBACK");
        assertThat(fallbackKpi.totalCourriers()).isEqualTo(2);
        assertThat(fallbackKpi.breakdown()).isNotEmpty();

        when(f.analyticsPort.queryCourrierSlaKpis(any(), anyInt())).thenReturn(List.of(Map.of(
                "unite_code", "DAF",
                "sens", "ARRIVEE",
                "statut_sla", "IMPUTE",
                "total", 4L,
                "avg_imputation_h", 1.5d,
                "avg_traitement_h", 18.0d
        )));
        CourrierKpiDashboardResponse chKpi = f.kpiService.getDashboard("DAF", 50);
        assertThat(chKpi.analyticsSource()).isEqualTo("CLICKHOUSE");
        assertThat(chKpi.breakdown()).hasSize(1);
        assertThat(chKpi.breakdown().getFirst().avgImputationHeures()).isEqualTo(1.5d);
    }

    private static byte[] minimalPdf(String marker) throws Exception {
        try (PDDocument doc = new PDDocument();
             var out = new java.io.ByteArrayOutputStream()) {
            doc.addPage(new org.apache.pdfbox.pdmodel.PDPage());
            try (var cs = new org.apache.pdfbox.pdmodel.PDPageContentStream(doc, doc.getPage(0))) {
                cs.beginText();
                cs.setFont(new org.apache.pdfbox.pdmodel.font.PDType1Font(
                        org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName.HELVETICA), 11);
                cs.newLineAtOffset(50, 700);
                cs.showText(marker.replaceAll("[^A-Za-z0-9\\- ]", ""));
                cs.endText();
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    private static final class Fixture {
        final GedProperties properties = new GedProperties();
        final AtomicReference<GedActor> actorRef = new AtomicReference<>();
        final GedIdentityPort identityPort;
        final GedDirectoryPort directoryPort;
        final GedAuditAnalyticsPort analyticsPort;
        final GedNotificationPort notificationPort;
        final List<GedNotificationCommand> notifications = new ArrayList<>();
        final Map<UUID, GedTypeDocumentEntity> types = new LinkedHashMap<>();
        final Map<UUID, GedDossierEntity> dossiers = new LinkedHashMap<>();
        final Map<UUID, GedDocumentEntity> docs = new LinkedHashMap<>();
        final Map<UUID, GedDocumentVersionEntity> versions = new LinkedHashMap<>();
        final Map<UUID, GedDocumentLienEntity> liens = new LinkedHashMap<>();
        final Map<UUID, GedAclEntity> acls = new LinkedHashMap<>();
        final Map<String, GedChronoCompteurEntity> compteurs = new LinkedHashMap<>();
        final List<GedAuditEvenementEntity> audits = new ArrayList<>();
        final Map<UUID, GecCorrespondantEntity> correspondants = new LinkedHashMap<>();
        final Map<UUID, GecCourrierEntity> courriers = new LinkedHashMap<>();
        final Map<UUID, GecImputationEntity> imputations = new LinkedHashMap<>();
        final Map<UUID, GecBordereauEntity> bordereaux = new LinkedHashMap<>();
        final Map<UUID, GecBordereauCourrierEntity> bordereauCourriers = new LinkedHashMap<>();
        final Map<UUID, byte[]> storedBytesByDocId = new LinkedHashMap<>();
        final Map<String, byte[]> binaryMap = new LinkedHashMap<>();

        final GecCourrierReferentielSeeder seeder;
        final GecSupport support;
        final GecCorrespondantService correspondantService;
        final GecCourrierService courrierService;
        final GecImputationService imputationService;
        final GecPdfGeneratorService pdfGeneratorService;
        final GecBordereauService bordereauService;
        final GecCourrierSlaScheduler slaScheduler;
        final GecKpiService kpiService;
        final GecCourrierController courrierController;

        Fixture() {
            identityPort = new GedIdentityPort() {
                @Override
                public Optional<GedActor> getCurrentActor() {
                    return Optional.ofNullable(actorRef.get());
                }

                @Override
                public GedActor requireCurrentActor() {
                    GedActor a = actorRef.get();
                    if (a == null) throw new GedAccessDeniedException("Unauthenticated");
                    return a;
                }

                @Override
                public void requirePermission(String code) {
                    if (!hasPermission(code)) throw new GedAccessDeniedException("Missing " + code);
                }

                @Override
                public boolean hasPermission(String code) {
                    GedActor a = actorRef.get();
                    return a != null && a.permissions().contains(code);
                }
            };

            directoryPort = mock(GedDirectoryPort.class);
            when(directoryPort.findUnitByCode("DG")).thenReturn(Optional.of(
                    new GedOrgUnit(UUID.randomUUID(), "DG", "Direction Générale", "/DG", null, true)));
            when(directoryPort.findUnitByCode("SERV_COURRIER")).thenReturn(Optional.of(
                    new GedOrgUnit(UUID.randomUUID(), "SERV_COURRIER", "Service Courrier", "/DG/SERV_COURRIER", "DG", true)));
            when(directoryPort.findUnitByCode("DAF")).thenReturn(Optional.of(
                    new GedOrgUnit(UUID.randomUUID(), "DAF", "Direction Financière", "/DG/DAF", "DG", true)));
            when(directoryPort.findUnitByCode("SERV_ACHATS")).thenReturn(Optional.of(
                    new GedOrgUnit(UUID.randomUUID(), "SERV_ACHATS", "Service Achats", "/DG/DAF/SERV_ACHATS", "DAF", true)));
            when(directoryPort.findUnitByCode("DT")).thenReturn(Optional.of(
                    new GedOrgUnit(UUID.randomUUID(), "DT", "Direction Technique", "/DG/DT", "DG", true)));
            when(directoryPort.findAncestorUnitCodes("SERV_COURRIER")).thenReturn(List.of("DG"));
            when(directoryPort.findAncestorUnitCodes("DAF")).thenReturn(List.of("DG"));
            when(directoryPort.findAncestorUnitCodes("SERV_ACHATS")).thenReturn(List.of("DAF", "DG"));
            when(directoryPort.findAncestorUnitCodes("DT")).thenReturn(List.of("DG"));
            when(directoryPort.findPosteByCode("POSTE_DIRECTEUR_DAF")).thenReturn(Optional.of(
                    new GedOrgPoste(UUID.randomUUID(), "POSTE_DIRECTEUR_DAF", "Directeur DAF", "DAF", "POSTE_DG", true)));
            when(directoryPort.findPosteByCode("POSTE_DT")).thenReturn(Optional.of(
                    new GedOrgPoste(UUID.randomUUID(), "POSTE_DT", "Directeur Technique", "DT", "POSTE_DG", true)));

            analyticsPort = mock(GedAuditAnalyticsPort.class);
            when(analyticsPort.queryCourrierSlaKpis(any(), anyInt())).thenReturn(List.of());
            notificationPort = notifications::add;

            GedBinaryStoragePort storagePort = new GedBinaryStoragePort() {
                @Override
                public GedStoredObject storeWorkingVersion(String b, String k, InputStream in, long len, String ct) {
                    try {
                        byte[] bytes = in.readAllBytes();
                        binaryMap.put(b + "|" + k, bytes);
                        // Extraction documentId de la clé <tenant>/<year>/<type>/<docId>/...
                        String[] parts = k.split("/");
                        if (parts.length >= 4) {
                            try {
                                storedBytesByDocId.put(UUID.fromString(parts[3]), bytes);
                            } catch (IllegalArgumentException ignored) {
                            }
                        }
                        String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
                        return new GedStoredObject(b, k, "v1", sha, bytes.length, false);
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                }

                @Override
                public GedStoredObject archiveWithWormLock(String b, String k, InputStream in, long len, String ct, LocalDate d) {
                    return storeWorkingVersion(b, k, in, len, ct);
                }

                @Override
                public InputStream openStream(String b, String k, String v) {
                    return new ByteArrayInputStream(binaryMap.getOrDefault(b + "|" + k, new byte[0]));
                }

                @Override
                public void setLegalHold(String b, String k, String v, boolean e) {
                }

                @Override
                public void deleteObjectIfUnlocked(String b, String k, String v) {
                }
            };

            GedTypeDocumentRepository typeRepo = mock(GedTypeDocumentRepository.class);
            when(typeRepo.save(any())).thenAnswer(inv -> {
                GedTypeDocumentEntity e = inv.getArgument(0);
                types.put(e.getId(), e);
                return e;
            });
            when(typeRepo.findByCodeIgnoreCase(anyString())).thenAnswer(inv -> {
                String c = inv.getArgument(0);
                return types.values().stream().filter(t -> t.getCode().equalsIgnoreCase(c)).findFirst();
            });
            when(typeRepo.findById(any())).thenAnswer(inv -> Optional.ofNullable(types.get(inv.<UUID>getArgument(0))));

            GedDossierRepository dossierRepo = mock(GedDossierRepository.class);
            when(dossierRepo.save(any())).thenAnswer(inv -> {
                GedDossierEntity d = inv.getArgument(0);
                dossiers.put(d.getId(), d);
                return d;
            });
            when(dossierRepo.findByTenantIdAndCodeIgnoreCase(anyString(), anyString())).thenAnswer(inv -> {
                String t = inv.getArgument(0), c = inv.getArgument(1);
                return dossiers.values().stream()
                        .filter(d -> d.getTenantId().equals(t) && d.getCode().equalsIgnoreCase(c)).findFirst();
            });
            when(dossierRepo.findByTenantIdAndId(anyString(), any())).thenAnswer(inv -> {
                String t = inv.getArgument(0);
                UUID id = inv.getArgument(1);
                return Optional.ofNullable(dossiers.get(id)).filter(d -> d.getTenantId().equals(t));
            });

            GedDocumentRepository docRepo = mock(GedDocumentRepository.class);
            when(docRepo.save(any())).thenAnswer(inv -> {
                GedDocumentEntity d = inv.getArgument(0);
                docs.put(d.getId(), d);
                return d;
            });
            when(docRepo.findByTenantIdAndId(anyString(), any())).thenAnswer(inv -> {
                String t = inv.getArgument(0);
                UUID id = inv.getArgument(1);
                return Optional.ofNullable(docs.get(id)).filter(d -> d.getTenantId().equals(t));
            });

            GedDocumentVersionRepository verRepo = mock(GedDocumentVersionRepository.class);
            when(verRepo.save(any())).thenAnswer(inv -> {
                GedDocumentVersionEntity v = inv.getArgument(0);
                versions.put(v.getId(), v);
                return v;
            });
            when(verRepo.findBySha256Hash(anyString())).thenReturn(List.of());

            GedDocumentLienRepository lienRepo = mock(GedDocumentLienRepository.class);
            when(lienRepo.save(any())).thenAnswer(inv -> {
                GedDocumentLienEntity l = inv.getArgument(0);
                liens.put(l.getId(), l);
                return l;
            });
            when(lienRepo.findByTypeCibleAndCibleId(anyString(), anyString())).thenAnswer(inv -> {
                String tc = inv.getArgument(0), ci = inv.getArgument(1);
                return liens.values().stream()
                        .filter(l -> l.getTypeCible().equals(tc) && l.getCibleId().equals(ci)).toList();
            });

            GedAclRepository aclRepo = mock(GedAclRepository.class);
            when(aclRepo.save(any())).thenAnswer(inv -> {
                GedAclEntity a = inv.getArgument(0);
                acls.put(a.getId(), a);
                return a;
            });
            when(aclRepo.findByCibleTypeAndCibleId(any(), any())).thenAnswer(inv -> {
                GedAclTargetType tt = inv.getArgument(0);
                UUID cid = inv.getArgument(1);
                return new ArrayList<>(acls.values().stream()
                        .filter(a -> a.getCibleType() == tt && a.getCibleId().equals(cid)).toList());
            });
            when(aclRepo.findByCibleTypeAndCibleIdIn(any(), any())).thenAnswer(inv -> {
                GedAclTargetType tt = inv.getArgument(0);
                Collection<UUID> ids = inv.getArgument(1);
                return new ArrayList<>(acls.values().stream()
                        .filter(a -> a.getCibleType() == tt && ids.contains(a.getCibleId())).toList());
            });

            GedChronoCompteurRepository compteurRepo = mock(GedChronoCompteurRepository.class);
            when(compteurRepo.findForUpdate(anyString(), any(), anyInt(), anyString())).thenAnswer(inv -> {
                String key = inv.getArgument(0) + "|" + inv.getArgument(1) + "|" + inv.getArgument(2) + "|" + inv.getArgument(3);
                return Optional.ofNullable(compteurs.get(key));
            });
            when(compteurRepo.save(any())).thenAnswer(inv -> {
                GedChronoCompteurEntity e = inv.getArgument(0);
                String key = e.getTenantId() + "|" + e.getTypeDocument().getId() + "|" + e.getAnnee() + "|" + e.getUniteCode();
                compteurs.put(key, e);
                return e;
            });

            GedAuditEvenementRepository auditRepo = mock(GedAuditEvenementRepository.class);
            when(auditRepo.findTopByOrderByHorodatageDescIdDesc()).thenAnswer(inv ->
                    audits.isEmpty() ? Optional.empty() : Optional.of(audits.get(audits.size() - 1)));
            when(auditRepo.save(any())).thenAnswer(inv -> {
                GedAuditEvenementEntity e = inv.getArgument(0);
                audits.add(e);
                return e;
            });

            GecCorrespondantRepository corrRepo = mock(GecCorrespondantRepository.class);
            when(corrRepo.save(any())).thenAnswer(inv -> {
                GecCorrespondantEntity c = inv.getArgument(0);
                correspondants.put(c.getId(), c);
                return c;
            });
            when(corrRepo.findByTenantIdAndId(anyString(), any())).thenAnswer(inv -> {
                String t = inv.getArgument(0);
                UUID id = inv.getArgument(1);
                return Optional.ofNullable(correspondants.get(id)).filter(c -> c.getTenantId().equals(t));
            });
            when(corrRepo.existsByTenantIdAndRaisonSocialeIgnoreCase(anyString(), anyString())).thenAnswer(inv -> {
                String t = inv.getArgument(0), r = inv.getArgument(1);
                return correspondants.values().stream()
                        .anyMatch(c -> c.getTenantId().equals(t) && c.getRaisonSociale().equalsIgnoreCase(r));
            });
            when(corrRepo.findByTenantIdOrderByRaisonSocialeAsc(anyString())).thenAnswer(inv -> {
                String t = inv.getArgument(0);
                return correspondants.values().stream().filter(c -> c.getTenantId().equals(t)).toList();
            });

            GecCourrierRepository courrierRepo = mock(GecCourrierRepository.class);
            when(courrierRepo.save(any())).thenAnswer(inv -> {
                GecCourrierEntity c = inv.getArgument(0);
                courriers.put(c.getId(), c);
                return c;
            });
            when(courrierRepo.existsByNumeroRegistreIgnoreCase(anyString())).thenAnswer(inv -> {
                String n = inv.getArgument(0);
                return courriers.values().stream().anyMatch(c -> c.getNumeroRegistre().equalsIgnoreCase(n));
            });
            when(courrierRepo.findDetailedByIdAndTenantId(any(), anyString())).thenAnswer(inv -> {
                UUID id = inv.getArgument(0);
                String t = inv.getArgument(1);
                return Optional.ofNullable(courriers.get(id)).filter(c -> c.getDocument().getTenantId().equals(t));
            });
            when(courrierRepo.findAllByTenantIdOrderByRecent(anyString())).thenAnswer(inv -> {
                String t = inv.getArgument(0);
                return courriers.values().stream().filter(c -> c.getDocument().getTenantId().equals(t)).toList();
            });
            when(courrierRepo.findAllByTenantIdAndSensOrderByRecent(anyString(), any())).thenAnswer(inv -> {
                String t = inv.getArgument(0);
                CourrierSens s = inv.getArgument(1);
                return courriers.values().stream()
                        .filter(c -> c.getDocument().getTenantId().equals(t) && c.getSens() == s).toList();
            });
            when(courrierRepo.findAllByTenantIdAndIdIn(anyString(), any())).thenAnswer(inv -> {
                String t = inv.getArgument(0);
                Collection<UUID> ids = inv.getArgument(1);
                return courriers.values().stream()
                        .filter(c -> c.getDocument().getTenantId().equals(t) && ids.contains(c.getId())).toList();
            });
            when(courrierRepo.findOpenWithSla(any())).thenAnswer(inv -> {
                Collection<String> closed = inv.getArgument(0);
                return courriers.values().stream()
                        .filter(c -> c.getDateEcheanceSla() != null && !closed.contains(c.getStatutTraitement()))
                        .toList();
            });

            GecImputationRepository impRepo = mock(GecImputationRepository.class);
            when(impRepo.save(any())).thenAnswer(inv -> {
                GecImputationEntity i = inv.getArgument(0);
                imputations.put(i.getId(), i);
                return i;
            });
            when(impRepo.findByIdAndTenantId(any(), anyString())).thenAnswer(inv -> {
                UUID id = inv.getArgument(0);
                String t = inv.getArgument(1);
                return Optional.ofNullable(imputations.get(id))
                        .filter(i -> i.getCourrier().getDocument().getTenantId().equals(t));
            });
            when(impRepo.findByCourrierIdAndTenantIdOrderByCreeLeAsc(any(), anyString())).thenAnswer(inv -> {
                UUID cid = inv.getArgument(0);
                String t = inv.getArgument(1);
                return imputations.values().stream()
                        .filter(i -> i.getCourrier().getId().equals(cid)
                                && i.getCourrier().getDocument().getTenantId().equals(t))
                        .sorted(Comparator.comparing(GecImputationEntity::getCreeLe))
                        .toList();
            });
            when(impRepo.findByCourrierIdInAndTenantIdOrderByCreeLeAsc(any(), anyString())).thenAnswer(inv -> {
                Collection<UUID> cids = inv.getArgument(0);
                String t = inv.getArgument(1);
                return imputations.values().stream()
                        .filter(i -> cids.contains(i.getCourrier().getId())
                                && i.getCourrier().getDocument().getTenantId().equals(t))
                        .sorted(Comparator.comparing(GecImputationEntity::getCreeLe))
                        .toList();
            });
            when(impRepo.findByCourrierIdAndStatutIn(any(), any())).thenAnswer(inv -> {
                UUID cid = inv.getArgument(0);
                Collection<String> sts = inv.getArgument(1);
                return imputations.values().stream()
                        .filter(i -> i.getCourrier().getId().equals(cid) && sts.contains(i.getStatut()))
                        .toList();
            });

            GecBordereauRepository bordereauRepo = mock(GecBordereauRepository.class);
            when(bordereauRepo.save(any())).thenAnswer(inv -> {
                GecBordereauEntity b = inv.getArgument(0);
                bordereaux.put(b.getId(), b);
                return b;
            });
            when(bordereauRepo.existsByNumeroBordereauIgnoreCase(anyString())).thenAnswer(inv -> {
                String n = inv.getArgument(0);
                return bordereaux.values().stream().anyMatch(b -> b.getNumeroBordereau().equalsIgnoreCase(n));
            });
            when(bordereauRepo.findAllByTenantIdOrderByGenereLeDesc(anyString())).thenAnswer(inv ->
                    new ArrayList<>(bordereaux.values()));

            GecBordereauCourrierRepository bcRepo = mock(GecBordereauCourrierRepository.class);
            when(bcRepo.save(any())).thenAnswer(inv -> {
                GecBordereauCourrierEntity bc = inv.getArgument(0);
                bordereauCourriers.put(bc.getId(), bc);
                return bc;
            });
            when(bcRepo.findByBordereauIdInAndTenantId(any(), anyString())).thenAnswer(inv -> {
                Collection<UUID> bids = inv.getArgument(0);
                return bordereauCourriers.values().stream().filter(bc -> bids.contains(bc.getBordereau().getId())).toList();
            });

            GedChronoService chronoService = new GedChronoService(compteurRepo);
            GedAuditChainService auditChainService = new GedAuditChainService(auditRepo, analyticsPort);
            GedAclEvaluator aclEvaluator = new GedAclEvaluator(directoryPort);
            GedDossierService dossierService = new GedDossierService(dossierRepo, identityPort, auditChainService, properties);
            GedMetadataSchemaValidator schemaValidator = new GedMetadataSchemaValidator();
            GedDocumentCoreService coreService = new GedDocumentCoreService(
                    docRepo, verRepo, lienRepo, typeRepo, dossierRepo, aclRepo,
                    dossierService, storagePort, identityPort, schemaValidator,
                    chronoService, aclEvaluator, auditChainService, properties, new GedPdfWatermarkService()
            );

            this.seeder = new GecCourrierReferentielSeeder(typeRepo, dossierRepo, properties);
            this.support = new GecSupport(properties, directoryPort, aclRepo, analyticsPort, notificationPort);
            this.correspondantService = new GecCorrespondantService(corrRepo, identityPort, auditChainService, support);
            this.imputationService = new GecImputationService(
                    courrierRepo, impRepo, lienRepo, coreService, identityPort, auditChainService, support);
            this.courrierService = new GecCourrierService(
                    courrierRepo, corrRepo, impRepo, dossierRepo, lienRepo, coreService, identityPort,
                    auditChainService, properties, support);
            this.pdfGeneratorService = new GecPdfGeneratorService();
            this.bordereauService = new GecBordereauService(
                    bordereauRepo, bcRepo, courrierRepo, typeRepo, dossierRepo, docRepo,
                    chronoService, coreService, pdfGeneratorService, identityPort, auditChainService, properties, support);
            this.slaScheduler = new GecCourrierSlaScheduler(courrierRepo, impRepo, properties, support);
            this.kpiService = new GecKpiService(courrierRepo, impRepo, coreService, analyticsPort, identityPort, support);
            this.courrierController = new GecCourrierController(
                    courrierService, imputationService, pdfGeneratorService, kpiService);
        }

        void setActor(GedActor actor) {
            actorRef.set(actor);
        }
    }
}
