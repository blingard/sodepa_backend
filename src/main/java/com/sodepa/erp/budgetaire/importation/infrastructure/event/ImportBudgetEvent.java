package com.sodepa.erp.budgetaire.importation.infrastructure.event;

import com.sodepa.erp.budgetaire.commun.OperationReferentiel;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Charge utile de la demande d'import : la version seule. Ses centaines de
 * lignes sont en table, le validateur les lit paginées.
 */
public record ImportBudgetEvent(UUID versionId) {

    public Map<String, Object> versCharge() {
        Map<String, Object> charge = new LinkedHashMap<>();
        charge.put("operation", OperationReferentiel.IMPORTER.name());
        charge.put("versionId", versionId.toString());
        return charge;
    }

    public static ImportBudgetEvent depuisCharge(Map<String, Object> charge) {
        try {
            return new ImportBudgetEvent(UUID.fromString(String.valueOf(charge == null ? null : charge.get("versionId"))));
        } catch (IllegalArgumentException e) {
            throw new RequeteInvalideException("DEMANDE_ILLISIBLE",
                    "La demande ne désigne pas lisiblement la version du budget à importer.");
        }
    }
}
