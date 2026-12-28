package com.sodepa.erp.budgetaire.paiement.application;

import com.sodepa.erp.budgetaire.paiement.application.outputs.PaiementOutput;
import com.sodepa.erp.share.erreurs.ConflitMetierException;

import java.util.Map;

/**
 * Ce que le budget répond à la Trésorerie.
 *
 * <p>
 * Un paiement refusé est un résultat, pas une exception : son signalement au
 * chef du budget doit être enregistré, et la Trésorerie, qui a déjà payé,
 * décide de la suite (RG-BUD-039).
 * </p>
 *
 * @param paiement paiement constaté, ou déjà connu ; nul s'il est refusé
 */
public record ResultatPaiement(PaiementOutput paiement, String code, String motif, Map<String, Object> details) {

    public static ResultatPaiement constate(PaiementOutput paiement) {
        return new ResultatPaiement(paiement, null, null, Map.of());
    }

    public static ResultatPaiement refuse(String code, String motif, Map<String, Object> details) {
        return new ResultatPaiement(null, code, motif, details);
    }

    /** Le paiement, ou un 409 avec le motif du refus. */
    public PaiementOutput exigerConstate() {
        if (paiement == null) {
            throw new ConflitMetierException(code, motif, details);
        }
        return paiement;
    }
}
