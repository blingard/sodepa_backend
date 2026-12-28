package com.sodepa.erp.budgetaire.engagement.infrastructure.event;

import com.sodepa.erp.budgetaire.commun.OperationReferentiel;
import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Charge utile d'une demande sur la liste de contrôle : le type de dépense et
 * le libellé pour un ajout, le motif pour un retrait ou un rétablissement.
 */
public record DemandePointControleEvent(OperationReferentiel operation, TypeDepense typeDepense, String libelle,
                                        String motif) {

    public Map<String, Object> versCharge() {
        Map<String, Object> charge = new LinkedHashMap<>();
        charge.put("operation", operation.name());
        if (typeDepense != null) {
            charge.put("typeDepense", typeDepense.name());
        }
        if (libelle != null) {
            charge.put("libelle", libelle);
        }
        if (motif != null) {
            charge.put("motif", motif);
        }
        return charge;
    }

    public static DemandePointControleEvent depuisCharge(Map<String, Object> charge) {
        try {
            Object type = charge.get("typeDepense");
            return new DemandePointControleEvent(OperationReferentiel.valueOf((String) charge.get("operation")),
                    type == null ? null : TypeDepense.valueOf((String) type), (String) charge.get("libelle"),
                    (String) charge.get("motif"));
        } catch (IllegalArgumentException | NullPointerException | ClassCastException e) {
            throw new RequeteInvalideException("DEMANDE_ILLISIBLE",
                    "La demande ne décrit pas lisiblement le changement de la liste de contrôle.");
        }
    }
}
