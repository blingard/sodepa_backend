package com.sodepa.erp.budgetaire.plan.infrastructure.event;

import com.sodepa.erp.budgetaire.commun.OperationReferentiel;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Charge utile de la demande d'import d'un plan de codification.
 *
 * <p>
 * Elle ne porte que l'identifiant de la version : l'instantané et les écarts
 * sont en tables (conception, D7). Un plan de quelques centaines d'éléments
 * n'a rien à faire dans une charge JSON, et le validateur lit les écarts
 * paginés.
 * </p>
 *
 * @param versionId version importée
 */
public record ImportPlanEvent(UUID versionId) {

    public Map<String, Object> versCharge() {
        Map<String, Object> charge = new LinkedHashMap<>();
        charge.put("operation", OperationReferentiel.IMPORTER.name());
        charge.put("versionId", versionId.toString());
        return charge;
    }

    public static ImportPlanEvent depuisCharge(Map<String, Object> charge) {
        try {
            if (charge == null || !OperationReferentiel.IMPORTER.name().equals(String.valueOf(charge.get("operation")))) {
                throw illisible();
            }
            return new ImportPlanEvent(UUID.fromString(String.valueOf(charge.get("versionId"))));
        } catch (IllegalArgumentException e) {
            throw illisible();
        }
    }

    private static RequeteInvalideException illisible() {
        return new RequeteInvalideException("DEMANDE_ILLISIBLE",
                "La demande ne désigne pas lisiblement la version du plan de codification à importer.");
    }
}
