package com.sodepa.erp.budgetaire.recette;

import com.sodepa.erp.budgetaire.engagement.AvecEngagements;
import com.sodepa.erp.budgetaire.execution.application.inputs.EngagementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.Imputation;
import com.sodepa.erp.budgetaire.execution.application.inputs.LiquidationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.OperationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PaiementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PieceOrigine;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.DemandeOperation;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.MoteurExecution;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.SituationLigneEntity;
import com.sodepa.erp.budgetaire.execution.infrastructure.repo.SituationLigneRepository;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.recette.application.inputs.ConstaterEncaissementInput;
import com.sodepa.erp.budgetaire.recette.application.outputs.EncaissementOutput;
import com.sodepa.erp.budgetaire.recette.infrastructure.adapter.EncaissementAdapter;
import com.sodepa.erp.budgetaire.recette.infrastructure.entities.LieuEncaissement;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Socle des tests de suivi : le budget 2026 du ranch de Ndokayo, exécuté
 * depuis janvier. L'horloge des tests est au 30/11/2026 : les mois écoulés
 * d'une année en cours ont besoin d'un exercice 2026 à côté de 2027.
 */
public abstract class AvecBudgetEnCours extends AvecEngagements {

    protected static final LocalDate OCTOBRE = LocalDate.of(2026, 10, 15);
    protected static final LocalDate JANVIER = LocalDate.of(2026, 1, 1);

    @Autowired protected MoteurExecution moteur;
    @Autowired protected EncaissementAdapter encaissements;
    @Autowired private SituationLigneRepository situations;

    protected UUID exercice2026;
    /** « Achat des vaccins » de 2026, 12 000 000 ouverts : un million par mois au prorata. */
    protected UUID vaccins2026;
    /** « Suivi sanitaire » de 2026, 2 400 000 ouverts. */
    protected UUID suivi2026;
    /** « Ventes de bovins » de 2026, 120 000 000 prévus. */
    protected UUID ventes2026;
    protected UUID structureFaro;
    protected String chefBudget;

    @BeforeEach
    void ouvrirLeBudgetEnCours() {
        exercice2026 = jeu.ajouterExercice(2026, EtatExercice.EXECUTOIRE);
        structureFaro = jeu.ajouterStructure("IT_FARO", "Ranch de Faro");
        vaccins2026 = ligne(jeu.structureNdokayo, jeu.achatVaccins, jeu.produitsVeterinaires, 12_000_000L);
        suivi2026 = ligne(jeu.structureNdokayo, jeu.suiviSanitaire, jeu.produitsVeterinaires, 2_400_000L);
        ventes2026 = ligne(jeu.structureNdokayo, jeu.suiviSanitaire, jeu.ventesBovins, 120_000_000L);
        chefBudget = jeu.titulaire(jeu.ajouterPoste("POSTE_CHEF_BUDGET", jeu.ndokayo), "Aissatou", "Budget");
    }

    /** Ligne de 2026, son crédit ouvert au 1er janvier. */
    protected UUID ligne(UUID structure, UUID element, UUID nature, long credit) {
        UUID id = jeu.ligneDe(exercice2026, structure, element, nature, credit);
        executer(DemandeOperation.ouverture(new OperationInput("ouverture-" + id, new PieceOrigine("BUDGET",
                "DECISION_EXECUTOIRE", "DG-2026-001"), JANVIER, List.of(new Imputation(id, credit)))));
        return id;
    }

    private void executer(DemandeOperation demande) {
        moteur.executer(demande).exigerAcceptee();
    }

    /** Engagement daté, sans passer par un bon : le journal seul compte pour les états du mois. */
    protected void engager(String bon, UUID ligne, long montant, LocalDate date) {
        executer(DemandeOperation.engagement(new EngagementInput(bon, new PieceOrigine("BUDGET", "BE", bon), date, null,
                List.of(new Imputation(ligne, montant)), true)));
    }

    protected void liquider(String numero, String bon, UUID ligne, long montant, LocalDate date) {
        executer(DemandeOperation.liquidation(new LiquidationInput(numero, new PieceOrigine("BUDGET", "LIQUIDATION",
                numero), date, bon, List.of(new Imputation(ligne, montant)), false)));
    }

    protected void payer(String numero, String bon, UUID ligne, long montant, LocalDate date) {
        executer(DemandeOperation.paiement(new PaiementInput(numero, new PieceOrigine("TRESORERIE", "PAIEMENT", numero),
                date, bon, List.of(new Imputation(ligne, montant)))));
    }

    protected long realise(UUID ligne) {
        em.flush();
        em.clear();
        return situations.findById(ligne).map(SituationLigneEntity::getRealise).orElse(0L);
    }

    protected static ConstaterEncaissementInput recette(String reference, UUID structure, UUID nature, long montant,
                                                        LocalDate date) {
        return new ConstaterEncaissementInput("CLE-" + reference, structure, null, nature, null, montant, date,
                LieuEncaissement.CAISSE_A, reference, "Coopérative de Ngaoundéré");
    }

    protected EncaissementOutput encaisser(String reference, long montant, LocalDate date) {
        return encaissements.constater(recette(reference, jeu.structureNdokayo, jeu.ventesBovins, montant, date));
    }
}
