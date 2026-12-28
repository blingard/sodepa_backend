package com.sodepa.erp.budgetaire.reallocation.application.outputs;

import com.sodepa.erp.budgetaire.depense.application.outputs.PieceOutput;
import com.sodepa.erp.budgetaire.reallocation.application.GesteReallocation;

import java.util.List;

/**
 * Dossier complet d'une réallocation (RG-BUD-019).
 *
 * @param recevabilite nulle une fois la demande exécutée ou close
 * @param question     complément attendu du demandeur
 * @param gestes       ce que l'utilisateur connecté peut faire maintenant
 */
public record ReallocationDetailOutput(ReallocationOutput reallocation, String justification, String impact,
                                       String risques, ClassementOutput classement, RecevabiliteOutput recevabilite,
                                       String question, NoteTechniqueOutput note, AvisComiteOutput avis,
                                       List<SaisineTutelleOutput> tutelles, DecisionReallocationOutput decision,
                                       ExecutionReallocationOutput execution, String motifRetour, String motifCloture,
                                       List<PieceOutput> pieces, List<EtapeReallocationOutput> historique,
                                       List<GesteReallocation> gestes) {
}
