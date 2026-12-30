package com.sodepa.erp.budgetaire;

import com.sodepa.erp.budgetaire.alerte.infrastructure.adapter.AlerteConsommation;
import com.sodepa.erp.budgetaire.alerte.infrastructure.adapter.EcouteConsommation;
import com.sodepa.erp.budgetaire.anomalie.infrastructure.adapter.AnomalieAdapter;
import com.sodepa.erp.budgetaire.caisse.infrastructure.adapter.CaisseBAdapter;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.ActesCampagne;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.CampagneAdapter;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.CampagneEnCours;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.ChronogrammeCampagne;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.DestinatairesCampagne;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.GroupeTravailAdapter;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.MembresGroupe;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.PiecesCampagne;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.RelanceCampagne;
import com.sodepa.erp.budgetaire.cloture.infrastructure.adapter.ClotureAdapter;
import com.sodepa.erp.budgetaire.cloture.infrastructure.adapter.FichesReport;
import com.sodepa.erp.budgetaire.cloture.infrastructure.adapter.ReportAdapter;
import com.sodepa.erp.budgetaire.cloture.infrastructure.adapter.RestesExercice;
import com.sodepa.erp.budgetaire.commun.ActionApresValidation;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.export.ExportListe;
import com.sodepa.erp.budgetaire.commun.export.ExportTableaux;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.DestinatairesBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.NumerosDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.PiecesDepense;
import com.sodepa.erp.budgetaire.ecart.infrastructure.adapter.EcartAdapter;
import com.sodepa.erp.budgetaire.ecart.infrastructure.adapter.EcartsDuMois;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.AnnulationEngagementAdapter;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.BonCommandeAdapter;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.CircuitSignatureEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.DossierEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.EditionEngagementAdapter;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.EngagementAdapter;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.EtablissementEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.GenerationBonCommande;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.PdfEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.PointControleAdapter;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.PropositionEngagementAdapter;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.ReglesEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.SignatureEngagementAdapter;
import com.sodepa.erp.budgetaire.etat.infrastructure.adapter.EtatsDepensesAdapter;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.CompteursAuJour;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.ExecutionBudgetaireAdapter;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.HistoriqueLigneAdapter;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.MoteurExecution;
import com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.DecisionExecutoireAdapter;
import com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.ExerciceBudgetaireAdapter;
import com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.regles.RegleCreationExercice;
import com.sodepa.erp.budgetaire.importation.infrastructure.adapter.ControlesImportBudget;
import com.sodepa.erp.budgetaire.importation.infrastructure.adapter.ImportBudgetAdapter;
import com.sodepa.erp.budgetaire.importation.infrastructure.lecture.LecteurBudgetExcel;
import com.sodepa.erp.budgetaire.importation.infrastructure.lecture.ModeleBudgetExcel;
import com.sodepa.erp.budgetaire.indicateur.infrastructure.adapter.IndicateurAdapter;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.BrancheNomenclature;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LignesImputablesAdapter;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.UsageReferentielsLignes;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.regles.RegleCreationLigne;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.adapter.LiquidationAdapter;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.adapter.PrononceLiquidation;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.adapter.PropositionLiquidation;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.adapter.RapprochementEcriture;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.adapter.SuitesDeSignature;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.adapter.NomenclatureAdapter;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.adapter.regles.RegleCreationElement;
import com.sodepa.erp.budgetaire.paie.infrastructure.adapter.PaieBudgetaireAdapter;
import com.sodepa.erp.budgetaire.paiement.infrastructure.adapter.PaiementAdapter;
import com.sodepa.erp.budgetaire.parametre.infrastructure.adapter.ParametreBudgetaireAdapter;
import com.sodepa.erp.budgetaire.plan.infrastructure.adapter.HistoriquePlansAdapter;
import com.sodepa.erp.budgetaire.plan.infrastructure.adapter.PlanCodificationAdapter;
import com.sodepa.erp.budgetaire.plan.infrastructure.adapter.RetraitsPlanCodification;
import com.sodepa.erp.budgetaire.plan.infrastructure.lecture.LecteurPlanExcel;
import com.sodepa.erp.budgetaire.plan.infrastructure.lecture.ModelePlanExcel;
import com.sodepa.erp.budgetaire.programmation.infrastructure.adapter.AvancementProgrammation;
import com.sodepa.erp.budgetaire.programmation.infrastructure.adapter.CdmtAdapter;
import com.sodepa.erp.budgetaire.programmation.infrastructure.adapter.EvaluationAdapter;
import com.sodepa.erp.budgetaire.programmation.infrastructure.adapter.PerformanceAdapter;
import com.sodepa.erp.budgetaire.programmation.infrastructure.adapter.ProgrammesCampagne;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.AnnexeAdapter;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.ArbitrageAdapter;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.AvancementPropositions;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.ComparaisonAdapter;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.ConsolidationAdapter;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.LectureProjet;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.NomsDimensions;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.PropositionAdapter;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.RepriseExecution;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.ValidationProjetAdapter;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.VersionsBudget;
import com.sodepa.erp.budgetaire.rapport.infrastructure.adapter.ExportRapport;
import com.sodepa.erp.budgetaire.rapport.infrastructure.adapter.GenerationRapports;
import com.sodepa.erp.budgetaire.rapport.infrastructure.adapter.RapportAdapter;
import com.sodepa.erp.budgetaire.rapport.infrastructure.adapter.RedactionRapport;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.ActesReallocationAdapter;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.AnalyseReallocationAdapter;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.ClassementReallocation;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.ConsultationReallocationAdapter;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.DecisionReallocationAdapter;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.DemandeReallocationAdapter;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.DossierReallocation;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.ExecutionReallocation;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.ExecutionReallocationAdapter;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.PdfReallocation;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.RelanceComite;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.SuiviReallocation;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.VersionsBudgetAdapter;
import com.sodepa.erp.budgetaire.recette.infrastructure.adapter.EncaissementAdapter;
import com.sodepa.erp.budgetaire.recette.infrastructure.adapter.FicheRecettesAdapter;
import com.sodepa.erp.budgetaire.recette.infrastructure.adapter.RapprochementMensuelAdapter;
import com.sodepa.erp.budgetaire.situation.infrastructure.adapter.SituationBudgetaireAdapter;
import com.sodepa.erp.budgetaire.transitoire.infrastructure.adapter.DisponibleTransitoire;
import com.sodepa.erp.budgetaire.transitoire.infrastructure.adapter.RegimeTransitoireAdapter;
import com.sodepa.erp.budgetaire.visa.infrastructure.adapter.VisaBudgetaireAdapter;
import com.sodepa.erp.ged.application.GedService;
import com.sodepa.erp.organigramme.infrastructure.adapter.PostesOccupes;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.MinioService;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.doublons.SignalementDoublon;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.support.PostgresIntegrationTest;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.application.WorkflowService;
import com.sodepa.erp.workflow.application.creation.ControleCreation;
import org.assertj.core.api.ThrowingConsumer;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

/**
 * Socle des tests d'intégration du module budgétaire : les adaptateurs réels,
 * sur PostgreSQL, avec le circuit maker-checker réel.
 *
 * <p>
 * Trois composants sont doublés, parce qu'ils sortent de la base :
 * </p>
 * <ul>
 *   <li>{@link WorkflowService}, le moteur générique (ClickHouse, MinIO,
 *       notifications). Le double reproduit les trois méthodes qu'appelle
 *       {@link CircuitReferentielBudgetaire} : la soumission écrit une vraie
 *       ligne dans {@code maker_checker_requests}, la décision la met à jour.
 *       Le contrôle d'expiration n'est pas rejoué ;</li>
 *   <li>{@link MinioService}, le stockage des pièces de la GED : les
 *       métadonnées et l'empreinte vont en base, le contenu nulle part ;</li>
 *   <li>{@link UtilsService}, qui lit l'utilisateur dans le jeton :
 *       {@link #connecte(String)} choisit qui agit. Les habilitations sont
 *       accordées : leur refus est couvert par les tests unitaires.</li>
 * </ul>
 *
 * <p>
 * Toutes les classes de test du module héritent de cette configuration sans
 * l'étendre : Spring met alors un seul contexte en cache pour toutes.
 * </p>
 */
@Import({
        BudgetaireIntegrationTest.HorlogeDeTest.class,
        CircuitReferentielBudgetaire.class,
        PerimetreBudgetaire.class,
        ExerciceBudgetaireAdapter.class,
        DecisionExecutoireAdapter.class,
        BrancheNomenclature.class,
        LigneBudgetaireAdapter.class,
        RegleCreationExercice.class,
        RegleCreationLigne.class,
        RegleCreationElement.class,
        ControleCreation.class,
        UsageReferentielsLignes.class,
        ParametreBudgetaireAdapter.class,
        ExecutionBudgetaireAdapter.class,
        MoteurExecution.class,
        RegimeTransitoireAdapter.class,
        DisponibleTransitoire.class,
        LignesDepense.class,
        NumerosDepense.class,
        PiecesDepense.class,
        DestinatairesBudget.class,
        PostesOccupes.class,
        VisaBudgetaireAdapter.class,
        ReglesEngagement.class,
        EtablissementEngagement.class,
        DossierEngagement.class,
        CircuitSignatureEngagement.class,
        GenerationBonCommande.class,
        EngagementAdapter.class,
        SignatureEngagementAdapter.class,
        AnnulationEngagementAdapter.class,
        BonCommandeAdapter.class,
        PointControleAdapter.class,
        PdfEngagement.class,
        EditionEngagementAdapter.class,
        PrononceLiquidation.class,
        LiquidationAdapter.class,
        SuitesDeSignature.class,
        AnomalieAdapter.class,
        PaiementAdapter.class,
        PaieBudgetaireAdapter.class,
        CaisseBAdapter.class,
        AlerteConsommation.class,
        EcouteConsommation.class,
        ActionApresValidation.class,
        PropositionEngagementAdapter.class,
        PropositionLiquidation.class,
        RapprochementEcriture.class,
        LignesImputablesAdapter.class,
        HistoriqueLigneAdapter.class,
        SituationBudgetaireAdapter.class,
        EtatsDepensesAdapter.class,
        ExportTableaux.class,
        ExportListe.class,
        ClassementReallocation.class,
        SuiviReallocation.class,
        DossierReallocation.class,
        PdfReallocation.class,
        DemandeReallocationAdapter.class,
        AnalyseReallocationAdapter.class,
        DecisionReallocationAdapter.class,
        ActesReallocationAdapter.class,
        ExecutionReallocation.class,
        ExecutionReallocationAdapter.class,
        ConsultationReallocationAdapter.class,
        VersionsBudgetAdapter.class,
        RelanceComite.class,
        CompteursAuJour.class,
        EncaissementAdapter.class,
        FicheRecettesAdapter.class,
        RapprochementMensuelAdapter.class,
        EcartsDuMois.class,
        EcartAdapter.class,
        IndicateurAdapter.class,
        RedactionRapport.class,
        GenerationRapports.class,
        ExportRapport.class,
        CampagneEnCours.class,
        ChronogrammeCampagne.class,
        DestinatairesCampagne.class,
        PiecesCampagne.class,
        ActesCampagne.class,
        CampagneAdapter.class,
        MembresGroupe.class,
        GroupeTravailAdapter.class,
        RelanceCampagne.class,
        ProgrammesCampagne.class,
        AvancementProgrammation.class,
        CdmtAdapter.class,
        PerformanceAdapter.class,
        EvaluationAdapter.class,
        NomsDimensions.class,
        AvancementPropositions.class,
        RepriseExecution.class,
        PropositionAdapter.class,
        LectureProjet.class,
        ConsolidationAdapter.class,
        ArbitrageAdapter.class,
        ValidationProjetAdapter.class,
        VersionsBudget.class,
        ComparaisonAdapter.class,
        AnnexeAdapter.class,
        RapportAdapter.class,
        RestesExercice.class,
        FichesReport.class,
        ClotureAdapter.class,
        ReportAdapter.class,
        GedService.class,
        NomenclatureAdapter.class,
        PlanCodificationAdapter.class,
        HistoriquePlansAdapter.class,
        RetraitsPlanCodification.class,
        LecteurPlanExcel.class,
        ImportBudgetAdapter.class,
        ControlesImportBudget.class,
        LecteurBudgetExcel.class,
        ModeleBudgetExcel.class,
        ModelePlanExcel.class,
})
public abstract class BudgetaireIntegrationTest extends PostgresIntegrationTest {

    /** « Aujourd'hui » des tests : le 30/11/2026 à 10 h, heure de Douala. */
    public static final Instant MAINTENANT = Instant.parse("2026-11-30T09:00:00Z");

    protected static final String CHEF_BUDGET = "11111111-1111-1111-1111-111111111111";
    protected static final String VALIDATEUR = "22222222-2222-2222-2222-222222222222";

    @TestConfiguration(proxyBeanMethods = false)
    static class HorlogeDeTest {
        @Bean
        Clock horlogeDeTest() {
            return Clock.fixed(MAINTENANT, ZoneId.of("Africa/Douala"));
        }
    }

    @MockitoBean
    protected WorkflowService workflowService;

    @MockitoBean
    protected UtilsService utilsService;

    /** Stockage des documents de la GED : aucun MinIO dans la tranche. */
    @MockitoBean
    protected MinioService minioService;

    @Autowired
    protected MakerCheckerRequestJpaRepo demandeRepository;

    private String utilisateurCourant;
    private boolean vueGlobale;

    @BeforeEach
    void brancherLeMoteurDeWorkflow() {
        connecte(CHEF_BUDGET);
        when(utilsService.detientUnePermission(Permissions.BUDGET_TOUTES_STRUCTURES)).thenAnswer(i -> vueGlobale);
        when(utilsService.getCurrentUserIdOrNull()).thenAnswer(i -> UUID.fromString(utilisateurCourant));
        when(utilsService.getCurrentUserData()).thenAnswer(i -> utilisateur(utilisateurCourant));

        when(workflowService.submitChange(any(MakerCheckerEntityName.class), anyString(), anyMap(),
                any(MakerCheckerOperationType.class))).thenAnswer(i -> {
            MakerCheckerRequestEntity demande = MakerCheckerRequestEntity.builder()
                    .id(UUID.randomUUID())
                    .entityName(i.getArgument(0))
                    .entityPk(i.getArgument(1))
                    .payload(i.<Map<String, Object>>getArgument(2))
                    .checkerOperationType(i.getArgument(3))
                    .makerId(utilisateurCourant)
                    .status(MakerCheckerStatus.PENDING)
                    .createdAt(MAINTENANT)
                    .expiredAt(MAINTENANT.plus(30, ChronoUnit.DAYS))
                    .build();
            return demandeRepository.save(demande).getId();
        });
        // Création avec contrôle des doublons : la demande garde sa clé, comme en vrai.
        when(workflowService.submitChange(any(MakerCheckerEntityName.class), anyString(), anyMap(),
                any(MakerCheckerOperationType.class), any(), any())).thenAnswer(i -> {
            SignalementDoublon doublon = i.getArgument(5);
            MakerCheckerRequestEntity demande = MakerCheckerRequestEntity.builder()
                    .id(UUID.randomUUID())
                    .entityName(i.getArgument(0))
                    .entityPk(i.getArgument(1))
                    .payload(i.<Map<String, Object>>getArgument(2))
                    .checkerOperationType(i.getArgument(3))
                    .makerId(utilisateurCourant)
                    .status(MakerCheckerStatus.PENDING)
                    .createdAt(MAINTENANT)
                    .expiredAt(MAINTENANT.plus(30, ChronoUnit.DAYS))
                    .build();
            if (doublon != null) {
                demande.setCleDoublon(doublon.cle());
                demande.setMotifDoublon(doublon.motif());
            }
            return demandeRepository.save(demande).getId();
        });

        doAnswer(i -> {
            MakerCheckerRequestEntity demande = demandeRepository.findById(i.getArgument(0)).orElseThrow();
            demande.setStatus(i.getArgument(1));
            demande.setNotes(i.getArgument(2));
            demande.setCheckerId(i.getArgument(3));
            demande.setDecidedAt(MAINTENANT);
            demandeRepository.save(demande);
            return null;
        }).when(workflowService).update(any(UUID.class), any(MakerCheckerStatus.class), any(), anyString());
    }

    /** Utilisateur au nom de qui se font les appels. */
    protected String connecte() {
        return utilisateurCourant;
    }

    /** Les appels suivants sont faits au nom de cet utilisateur, qui voit toutes les structures. */
    protected void connecte(String userId) {
        utilisateurCourant = userId;
        vueGlobale = true;
    }

    /** Comme {@link #connecte}, sans la vue globale : ses postes donnent son périmètre (US-BUD-115). */
    protected void connecteEnUnite(String userId) {
        utilisateurCourant = userId;
        vueGlobale = false;
    }

    /** Seul ce titulaire détient l'habilitation, quand un adaptateur demande qui peut agir. */
    protected void pouvoir(Permissions permission, Supplier<String> titulaire) {
        when(utilsService.detientUnePermission(permission)).thenAnswer(i -> connecte().equals(titulaire.get()));
    }

    protected static MockMultipartFile pdf(String nom) {
        return new MockMultipartFile("document", nom + ".pdf", "application/pdf",
                ("%PDF-1.7 " + nom).getBytes(StandardCharsets.UTF_8));
    }

    protected static ThrowingConsumer<Throwable> refus(String code) {
        return e -> assertThat(e).isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", code);
    }

    /** Message sans espaces : les milliers sont séparés par une espace fine insécable. */
    protected static String compact(String message) {
        return message.replaceAll("[\\s\\u00a0\\u202f]", "");
    }

    private static UserData utilisateur(String userId) {
        return new UserData("u-" + userId.substring(0, 4), "Utilisateur de test", userId, Set.of(), "test@sodepa.cm",
                Set.of(), "session", "jwt", "iam", Set.of(), false);
    }
}
