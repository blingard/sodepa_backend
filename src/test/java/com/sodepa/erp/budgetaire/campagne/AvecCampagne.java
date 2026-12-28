package com.sodepa.erp.budgetaire.campagne;

import com.sodepa.erp.budgetaire.BudgetaireIntegrationTest;
import com.sodepa.erp.budgetaire.JeuBudgetaire;
import com.sodepa.erp.budgetaire.campagne.application.EtapeCampagne;
import com.sodepa.erp.budgetaire.campagne.application.RoleMembre;
import com.sodepa.erp.budgetaire.campagne.application.inputs.OuvrirCampagneInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.PreparerGroupeInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.SignerGroupeInput;
import com.sodepa.erp.budgetaire.campagne.application.outputs.CampagneOutput;
import com.sodepa.erp.budgetaire.campagne.application.outputs.EtapeCampagneOutput;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.CampagneAdapter;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.GroupeTravailAdapter;
import com.sodepa.erp.budgetaire.depense.application.MessageBudget;
import com.sodepa.erp.budgetaire.execution.application.inputs.EngagementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.Imputation;
import com.sodepa.erp.budgetaire.execution.application.inputs.LiquidationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.OperationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PieceOrigine;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.DemandeOperation;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.MoteurExecution;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.programmation.application.inputs.DossierProgrammeInput;
import com.sodepa.erp.budgetaire.programmation.application.inputs.RedigerPerformanceInput;
import com.sodepa.erp.budgetaire.programmation.application.inputs.ReviserCdmtInput;
import com.sodepa.erp.budgetaire.programmation.infrastructure.adapter.CdmtAdapter;
import com.sodepa.erp.budgetaire.programmation.infrastructure.adapter.PerformanceAdapter;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Socle des tests d'élaboration : le budget 2027 se prépare au 30/11/2026,
 * pendant que celui de 2026 s'exécute au ranch de Ndokayo. Chacun n'a que les
 * pouvoirs de sa fonction.
 */
@RecordApplicationEvents
public abstract class AvecCampagne extends BudgetaireIntegrationTest {

    protected static final int N = 2027;
    protected static final LocalDate JANVIER = LocalDate.of(2026, 1, 1);

    @Autowired protected TestEntityManager em;
    @Autowired protected ApplicationEvents evenements;
    @Autowired protected MoteurExecution moteur;
    @Autowired protected CampagneAdapter campagnes;
    @Autowired protected GroupeTravailAdapter groupes;
    @Autowired protected CdmtAdapter cdmts;
    @Autowired protected PerformanceAdapter performances;

    protected JeuBudgetaire jeu;
    protected String dpd;
    protected String dg;
    protected String chefProgramme;
    protected String directeur;
    protected String chefBudget;
    protected String president;
    protected String secretaire;
    protected UUID exercice2026;
    /** « Achat des vaccins » de 2026 : 12 000 000 ouverts, 5 000 000 engagés, 3 000 000 liquidés. */
    protected UUID vaccins2026;

    @BeforeEach
    void preparerLesActeurs() {
        jeu = JeuBudgetaire.enBase(em);
        dpd = jeu.titulaire(jeu.ajouterPoste("POSTE_CHEF_DPD", jeu.ndokayo), "Walters", "Dpd");
        dg = jeu.titulaire(jeu.ajouterPoste("POSTE_DG", jeu.ndokayo), "Denis", "Dg");
        chefBudget = jeu.titulaire(jeu.ajouterPoste("POSTE_CHEF_BUDGET", jeu.ndokayo), "Aissatou", "Budget");
        directeur = jeu.titulaire(jeu.duo, "Oumarou", "Directeur");
        chefProgramme = jeu.compte("Aime", "Programme");
        president = jeu.compte("Paul", "President");
        secretaire = jeu.compte("Sali", "Secretaire");
        em.find(ElementProgrammatiqueEntity.class, jeu.programme).setResponsableId(UUID.fromString(chefProgramme));
        exercice2026 = jeu.ajouterExercice(2026, EtatExercice.EXECUTOIRE);
        vaccins2026 = ligneExecutee(exercice2026, jeu.achatVaccins, jeu.produitsVeterinaires, 12_000_000L, JANVIER);
        moteur.executer(DemandeOperation.engagement(new EngagementInput("BE-1", new PieceOrigine("BUDGET", "BE", "BE-1"),
                LocalDate.of(2026, 3, 2), null, List.of(new Imputation(vaccins2026, 5_000_000L)), true))).exigerAcceptee();
        moteur.executer(DemandeOperation.liquidation(new LiquidationInput("LIQ-1", new PieceOrigine("BUDGET",
                "LIQUIDATION", "LIQ-1"), LocalDate.of(2026, 4, 2), "BE-1",
                List.of(new Imputation(vaccins2026, 3_000_000L)), false))).exigerAcceptee();

        pouvoir(Permissions.PREPARER_BUDGET_CAMPAGNE, () -> dpd);
        pouvoir(Permissions.SIGNER_BUDGET_CAMPAGNE, () -> dg);
        pouvoir(Permissions.VALIDER_BUDGET_PROJET, () -> dg);
        pouvoir(Permissions.EVALUER_BUDGET_EXECUTION, () -> dpd);
        pouvoir(Permissions.PROGRAMMER_BUDGET, () -> chefProgramme);
        pouvoir(Permissions.PREPARER_BUDGET_AVANT_PROJET, () -> directeur);
        pouvoir(Permissions.TRANSMETTRE_BUDGET_AVANT_PROJET, () -> directeur);
        pouvoir(Permissions.CONSOLIDER_BUDGET_PROJET, () -> chefBudget);
    }

    protected UUID ligneExecutee(UUID exercice, UUID element, UUID nature, long credit, LocalDate ouverture) {
        UUID id = jeu.ligneDe(exercice, jeu.structureNdokayo, element, nature, credit);
        moteur.executer(DemandeOperation.ouverture(new OperationInput("ouverture-" + id, new PieceOrigine("BUDGET",
                "DECISION_EXECUTOIRE", "DG-1"), ouverture, List.of(new Imputation(id, credit))))).exigerAcceptee();
        return id;
    }

    protected void recette(UUID ligne, long montant, LocalDate date) {
        String cle = "RECETTE-" + ligne + date;
        moteur.executer(DemandeOperation.recette(new OperationInput(cle, new PieceOrigine("BUDGET", "ENCAISSEMENT", cle),
                date, List.of(new Imputation(ligne, montant))))).exigerAcceptee();
    }

    /** Circulaire reçue le 01/07/2026, lettre signée : la campagne reçoit des travaux. */
    protected CampagneOutput campagneOuverte() {
        connecte(dpd);
        campagnes.ouvrirCampagne(new OuvrirCampagneInput(N, "CIRC-PR-2026-01", LocalDate.of(2026, 7, 1), null));
        campagnes.soumettreLettre(N);
        connecte(dg);
        return campagnes.signerLettre(N);
    }

    protected void groupeSigne() {
        connecte(dpd);
        groupes.preparerGroupe(new PreparerGroupeInput(N, List.of(membre(president, RoleMembre.PRESIDENT),
                membre(secretaire, RoleMembre.SECRETAIRE), membre(chefBudget, RoleMembre.MEMBRE))));
        groupes.soumettreGroupe(N);
        connecte(dg);
        groupes.signerGroupe(new SignerGroupeInput(N, "DEC-2026-041"));
    }

    protected static PreparerGroupeInput.Membre membre(String compte, RoleMembre role) {
        return new PreparerGroupeInput.Membre(UUID.fromString(compte), role);
    }

    /** CDMT de la campagne de vaccination à ce montant, puis projet de performance, tous deux validés. */
    protected void programmationValidee(long montant) {
        connecte(chefProgramme);
        DossierProgrammeInput programme = new DossierProgrammeInput(N, jeu.programme);
        cdmts.reviserCdmt(new ReviserCdmtInput(N, jeu.programme, List.of(
                activite(jeu.campagneVaccination, montant), activite(jeu.suiviSanitaire, 1_000_000L))));
        cdmts.soumettreCdmt(programme);
        connecte(president);
        cdmts.validerCdmt(programme);
        connecte(chefProgramme);
        performances.redigerPerformance(new RedigerPerformanceInput(N, jeu.programme, "Protéger le cheptel",
                "Vacciner 95 % des bovins", null, List.of(cible(jeu.campagneVaccination), cible(jeu.suiviSanitaire))));
        performances.soumettrePerformance(programme);
        connecte(president);
        performances.validerPerformance(programme);
    }

    protected static ReviserCdmtInput.ActiviteCdmtSaisie activite(UUID id, Long... montants) {
        List<Long> annees = montants.length == 1 ? List.of(montants[0], montants[0], montants[0]) : List.of(montants);
        return new ReviserCdmtInput.ActiviteCdmtSaisie(id, annees, List.of(new ReviserCdmtInput.IndicateurTriennalSaisi(
                "Taux de vaccination", "%", List.of(BigDecimal.valueOf(90), BigDecimal.valueOf(92), BigDecimal.valueOf(95)))));
    }

    protected static RedigerPerformanceInput.ActivitePerformanceSaisie cible(UUID id) {
        return new RedigerPerformanceInput.ActivitePerformanceSaisie(id, List.of(new RedigerPerformanceInput.CibleActivite(
                "Taux de vaccination", "%", BigDecimal.valueOf(90))));
    }

    protected EtapeCampagneOutput etape(EtapeCampagne etape) {
        return campagnes.consulterCampagne(N).etapes().get(etape.numero() - 1);
    }

    protected List<MessageBudget> messagesPour(String compte) {
        return evenements.stream(MessageBudget.class).filter(m -> m.comptes().contains(UUID.fromString(compte))).toList();
    }
}
