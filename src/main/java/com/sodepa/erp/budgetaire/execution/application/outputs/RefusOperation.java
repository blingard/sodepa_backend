package com.sodepa.erp.budgetaire.execution.application.outputs;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Motif d'un refus, lisible par l'utilisateur (F-BUD-035).
 *
 * @param code           stable, pour le programme appelant ({@code CREDIT_INSUFFISANT}…)
 * @param message        en français, pour l'utilisateur
 * @param ligneId        ligne en cause, s'il y en a une
 * @param disponible     disponible restant de cette ligne
 * @param montantDemande ce que l'opération lui retirait
 */
public record RefusOperation(String code, String message, UUID ligneId, Long disponible, Long montantDemande) {

    public static RefusOperation simple(String code, String message) {
        return new RefusOperation(code, message, null, null, null);
    }

    /** Valeurs rendues au client sous {@code details}. */
    public Map<String, Object> details() {
        Map<String, Object> details = new LinkedHashMap<>();
        if (ligneId != null) {
            details.put("ligneId", ligneId);
        }
        if (disponible != null) {
            details.put("disponible", disponible);
        }
        if (montantDemande != null) {
            details.put("montantDemande", montantDemande);
        }
        return details;
    }
}
