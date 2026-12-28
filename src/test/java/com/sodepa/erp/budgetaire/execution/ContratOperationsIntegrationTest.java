package com.sodepa.erp.budgetaire.execution;

import com.sodepa.erp.budgetaire.BudgetaireIntegrationTest;
import com.sodepa.erp.budgetaire.JeuBudgetaire;
import com.sodepa.erp.budgetaire.execution.application.ExecutionBudgetaire;
import com.sodepa.erp.budgetaire.execution.application.inputs.CorrectionInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.DesengagementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.EngagementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.Imputation;
import com.sodepa.erp.budgetaire.execution.application.inputs.LiquidationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.OperationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PaiementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PieceOrigine;
import com.sodepa.erp.budgetaire.execution.application.outputs.ResultatOperation;
import com.sodepa.erp.budgetaire.execution.application.outputs.ResultatOperation.Statut;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.DemandeOperation;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.MoteurExecution;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.ligne.application.SituationLigne;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * US-BUD-240 sur une base réelle : liquidation, paiement, recette, et refus sans
 * effet sur la transaction de l'appelant. Hors transaction de test, comme
 * {@link ExecutionBudgetaireIntegrationTest}.
 */
@DisplayName("US-BUD-240 — contrat d'opérations pour les autres modules")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ContratOperationsIntegrationTest extends BudgetaireIntegrationTest {

    @Autowired private ExecutionBudgetaire execution;
    @Autowired private MoteurExecution moteur;
    @Autowired private TestEntityManager em;
    @Autowired private PlatformTransactionManager transactions;

    private JeuBudgetaire jeu;
    private UUID vaccins;
    private UUID suivi;
    private UUID ventes;

    @BeforeEach
    void preparer() {
        jeu = enTransaction(() -> JeuBudgetaire.enBase(em));
        enTransaction(() -> {
            vaccins = jeu.ligne(jeu.achatVaccins, jeu.produitsVeterinaires, 10_000_000L);
            suivi = jeu.ligne(jeu.suiviSanitaire, jeu.produitsVeterinaires, 2_500_000L);
            ventes = jeu.ligne(jeu.suiviSanitaire, jeu.ventesBovins, 5_000_000L);
            jeu.exerciceA(EtatExercice.EXECUTOIRE);
            return null;
        });
        execution.ouvrir(new OperationInput("OUV", piece("DECISION"), null, List.of(
                new Imputation(vaccins, 10_000_000L), new Imputation(suivi, 2_500_000L),
                new Imputation(ventes, 5_000_000L)))).exigerAcceptee();
    }

    @AfterEach
    void nettoyer() {
        enTransaction(() -> {
            jeu.effacer();
            return null;
        });
    }

    private <T> T enTransaction(Supplier<T> action) {
        return new TransactionTemplate(transactions).execute(statut -> action.get());
    }

    private static PieceOrigine piece(String reference) {
        return new PieceOrigine("ACHATS", "PIECE", reference);
    }

    private ResultatOperation engager(String cle, Imputation... imputations) {
        return execution.engager(new EngagementInput(cle, piece(cle), null, null, List.of(imputations)));
    }

    private ResultatOperation liquider(String cle, String be, boolean definitive, Imputation... imputations) {
        return execution.liquider(new LiquidationInput(cle, piece(cle), null, be, List.of(imputations), definitive));
    }

    private ResultatOperation payer(String cle, String be, UUID ligne, long montant) {
        return execution.constaterPaiement(new PaiementInput(cle, piece(cle), null, be,
                List.of(new Imputation(ligne, montant))));
    }

    @Test
    @DisplayName("Engager deux fois avec la même clé : un seul engagement, le même résultat")
    void appelIdempotent() {
        ResultatOperation premier = engager("BE-1", new Imputation(vaccins, 2_300_000L));
        ResultatOperation second = engager("BE-1", new Imputation(vaccins, 2_300_000L));

        assertThat(second.operationId()).isEqualTo(premier.operationId());
        assertThat(second.lignes()).isEqualTo(premier.lignes());
        assertThat(execution.situation(vaccins).engage()).isEqualTo(2_300_000L);
    }

    @Test
    @DisplayName("Un refus n'annule pas ce que l'appelant était en train d'écrire")
    void pasDEffetDeBord() {
        ResultatOperation refus = enTransaction(() -> {
            jeu.ajouterUnite("IT_APPELANT", "Écrite par l'appelant", "/IT_APPELANT");
            return engager("BE-2", new Imputation(vaccins, 99_000_000L));
        });

        assertThat(refus.refus().code()).isEqualTo("CREDIT_INSUFFISANT");
        assertThat(refus.refus().disponible()).isEqualTo(10_000_000L);
        long ecrites = enTransaction(() -> ((Number) em.getEntityManager().createQuery(
                "select count(u) from UniteOrganisationnelleEntity u where u.code = 'IT_APPELANT'")
                .getSingleResult()).longValue());
        assertThat(ecrites).as("la transaction de l'appelant a abouti").isEqualTo(1);
    }

    @Test
    @DisplayName("L'engagement du budget rejoint sa transaction : si le bon d'engagement échoue, rien n'est engagé")
    void moteurDansLaTransaction() {
        assertThatThrownBy(() -> enTransaction(() -> {
            moteur.executer(DemandeOperation.engagement(new EngagementInput("BE-3", piece("BE-3"), null, null,
                    List.of(new Imputation(vaccins, 1_000_000L))))).exigerAcceptee();
            throw new IllegalStateException("numéro indisponible");
        })).hasMessage("numéro indisponible");

        assertThat(execution.situation(vaccins).engage()).isZero();
    }

    @Test
    @DisplayName("Liquidation partielle puis définitive : liquidé 2,2 M, le reliquat de 100 000 redevient disponible")
    void liquidation() {
        engager("BE-4", new Imputation(vaccins, 2_300_000L)).exigerAcceptee();

        liquider("LIQ-4-1", "BE-4", false, new Imputation(vaccins, 1_500_000L)).exigerAcceptee();
        assertThat(execution.situation(vaccins).disponible()).as("liquider ne consomme rien de plus")
                .isEqualTo(7_700_000L);
        ResultatOperation exces = liquider("LIQ-4-X", "BE-4", false, new Imputation(vaccins, 900_000L));
        assertThat(exces.refus().code()).isEqualTo("LIQUIDATION_EXCESSIVE");
        assertThat(exces.refus().disponible()).isEqualTo(800_000L);
        liquider("LIQ-4-2", "BE-4", true, new Imputation(vaccins, 700_000L)).exigerAcceptee();

        SituationLigne s = execution.situation(vaccins);
        assertThat(s.liquide()).isEqualTo(2_200_000L);
        assertThat(s.engage()).isEqualTo(2_200_000L);
        assertThat(s.disponible()).isEqualTo(7_800_000L);
        assertThat(execution.desengager(new DesengagementInput("ANN-4", piece("ANN-4"), null, "BE-4",
                List.of(new Imputation(vaccins, 1L)))).refus().code())
                .as("ce qui est liquidé ne se désengage plus").isEqualTo("DESENGAGEMENT_EXCESSIF");
    }

    @Test
    @DisplayName("Paiement : au plus le liquidé ; rejoué, il ne compte qu'une fois ; la liquidation payée ne se corrige plus")
    void paiement() {
        engager("BE-5", new Imputation(vaccins, 2_300_000L)).exigerAcceptee();
        assertThat(payer("VIR-0", "BE-5", vaccins, 1L).refus().code()).isEqualTo("PAIEMENT_EXCESSIF");
        liquider("LIQ-5", "BE-5", false, new Imputation(vaccins, 2_300_000L)).exigerAcceptee();

        payer("VIR-5", "BE-5", vaccins, 2_300_000L).exigerAcceptee();
        assertThat(payer("VIR-5", "BE-5", vaccins, 2_300_000L).statut()).isEqualTo(Statut.REJOUEE);

        assertThat(execution.situation(vaccins).paye()).isEqualTo(2_300_000L);
        for (String cle : List.of("LIQ-5", "BE-5")) {
            assertThat(execution.corriger(new CorrectionInput("CORR-" + cle, piece("NC"), null, cle, "Erreur"))
                    .refus().code()).as(cle).isEqualTo("CORRECTION_IMPOSSIBLE");
        }
        execution.corriger(new CorrectionInput("CORR-VIR-5", piece("NC"), null, "VIR-5", "Virement rejeté"))
                .exigerAcceptee();
        execution.corriger(new CorrectionInput("CORR-LIQ-5-BIS", piece("NC"), null, "LIQ-5", "Facture erronée"))
                .exigerAcceptee();
        assertThat(execution.situation(vaccins).liquide()).isZero();
    }

    @Test
    @DisplayName("Recette : imputée au-delà de la prévision, jamais sur une ligne de dépense ; une dépense jamais sur une recette")
    void recetteEtSens() {
        execution.imputerRecette(new OperationInput("REC-1", piece("REC-1"), null,
                List.of(new Imputation(ventes, 6_000_000L)))).exigerAcceptee();

        assertThat(enTransaction(() -> ((Number) em.getEntityManager().createNativeQuery(
                "SELECT realise FROM budget_ligne_situation WHERE ligne_id = :l").setParameter("l", ventes)
                .getSingleResult()).longValue())).isEqualTo(6_000_000L);
        assertThat(execution.imputerRecette(new OperationInput("REC-2", piece("REC-2"), null,
                List.of(new Imputation(vaccins, 1_000L)))).refus().code()).isEqualTo("SENS_DE_LIGNE_INCOMPATIBLE");
        assertThat(engager("BE-6", new Imputation(ventes, 1_000L)).refus().code())
                .isEqualTo("SENS_DE_LIGNE_INCOMPATIBLE");
    }

    @Test
    @DisplayName("Justification de caisse : l'engagement passe sur les lignes réelles, liquidé et payé, sans peser deux fois")
    void justificationDeCaisse() {
        engager("CAISSE-1", new Imputation(suivi, 1_500_000L)).exigerAcceptee();

        ResultatOperation r = enTransaction(() -> moteur.executer(DemandeOperation.justification(new PaiementInput(
                "JUST-1", piece("JUST-1"), null, "CAISSE-1", List.of(new Imputation(vaccins, 1_380_000L))))));

        assertThat(r.acceptee()).isTrue();
        SituationLigne caisse = execution.situation(suivi);
        SituationLigne reelle = execution.situation(vaccins);
        assertThat(caisse.engage()).isEqualTo(120_000L);
        assertThat(reelle.engage()).isEqualTo(1_380_000L);
        assertThat(reelle.liquide()).isEqualTo(1_380_000L);
        assertThat(reelle.paye()).isEqualTo(1_380_000L);
        assertThat(enTransaction(() -> moteur.executer(DemandeOperation.justification(new PaiementInput("JUST-2",
                piece("JUST-2"), null, "CAISSE-1", List.of(new Imputation(vaccins, 120_001L))))))
                .refus().code()).isEqualTo("JUSTIFICATION_EXCESSIVE");
    }
}
