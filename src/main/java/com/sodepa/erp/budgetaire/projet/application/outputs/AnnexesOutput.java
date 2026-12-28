package com.sodepa.erp.budgetaire.projet.application.outputs;

import com.sodepa.erp.budgetaire.campagne.application.outputs.PieceCampagneOutput;
import com.sodepa.erp.budgetaire.projet.application.PartieAnnexe;
import com.sodepa.erp.budgetaire.projet.application.TypeAnnexe;

import java.time.Instant;
import java.util.List;

/**
 * Annexes du projet de budget (US-BUD-514).
 *
 * @param exploitation   charges et produits, par nature
 * @param investissement dépenses d'investissement, par nature et structure
 * @param capital        plan d'opérations en capital : investissements et leurs sources
 * @param aCompleter     l'utilisateur peut compléter et joindre les plans
 */
public record AnnexesOutput(int annee, int numero, List<PosteAnnexe> exploitation, List<PosteAnnexe> investissement,
                            List<PosteAnnexe> capital, List<PlanAnnexe> plans, boolean aCompleter) {

    public record PosteAnnexe(PartieAnnexe partie, String code, String libelle, long montant) {
    }

    /**
     * @param propose le plan vient des lignes et n'a pas encore été complété
     * @param solde   ressources moins emplois, par colonne ; cumulé de mois en mois pour la trésorerie
     */
    public record PlanAnnexe(TypeAnnexe type, String libelle, boolean propose, List<RangeePlan> rangees, List<Long> solde,
                       String jointPar, Instant jointLe, List<PieceCampagneOutput> pieces) {
    }

    public record RangeePlan(PartieAnnexe partie, String libelle, List<Long> montants) {
    }
}
