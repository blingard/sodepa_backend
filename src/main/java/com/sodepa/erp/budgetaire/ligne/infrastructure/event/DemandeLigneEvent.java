package com.sodepa.erp.budgetaire.ligne.infrastructure.event;

import com.sodepa.erp.budgetaire.commun.OperationReferentiel;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Charge utile d'une demande portant sur une ligne budgétaire.
 *
 * <p>
 * Une création porte la combinaison, la source et le crédit ; une modification
 * porte l'état voulu de la source et du crédit (une source absente est une
 * source retirée) ; une suppression ne porte que son motif.
 * </p>
 *
 * @param operation     créer, modifier ou supprimer
 * @param exerciceId    exercice (création)
 * @param structureId   structure (création)
 * @param elementId     élément de la nomenclature (création)
 * @param natureId      nature (création)
 * @param sourceId      source de financement (création, modification)
 * @param creditInitial crédit en FCFA (création, modification)
 * @param motif         motif (suppression)
 */
public record DemandeLigneEvent(
        OperationReferentiel operation,
        UUID exerciceId,
        UUID structureId,
        UUID elementId,
        UUID natureId,
        UUID sourceId,
        Long creditInitial,
        String motif
) {

    public static DemandeLigneEvent creation(UUID exerciceId, UUID structureId, UUID elementId, UUID natureId,
                                             UUID sourceId, long creditInitial) {
        return new DemandeLigneEvent(OperationReferentiel.CREER, exerciceId, structureId, elementId, natureId, sourceId,
                creditInitial, null);
    }

    public static DemandeLigneEvent modification(UUID sourceId, long creditInitial) {
        return new DemandeLigneEvent(OperationReferentiel.MODIFIER, null, null, null, null, sourceId, creditInitial, null);
    }

    public static DemandeLigneEvent suppression(String motif) {
        return new DemandeLigneEvent(OperationReferentiel.SUPPRIMER, null, null, null, null, null, null, motif);
    }

    public Map<String, Object> versCharge() {
        Map<String, Object> charge = new LinkedHashMap<>();
        charge.put("operation", operation.name());
        ajouter(charge, "exerciceId", exerciceId);
        ajouter(charge, "structureId", structureId);
        ajouter(charge, "elementId", elementId);
        ajouter(charge, "natureId", natureId);
        ajouter(charge, "sourceId", sourceId);
        if (creditInitial != null) {
            charge.put("creditInitial", creditInitial);
        }
        if (motif != null) {
            charge.put("motif", motif);
        }
        return charge;
    }

    public static DemandeLigneEvent depuisCharge(Map<String, Object> charge) {
        if (charge == null) {
            throw illisible();
        }
        try {
            OperationReferentiel operation = OperationReferentiel.valueOf(charge.get("operation").toString());
            if (operation != OperationReferentiel.CREER && operation != OperationReferentiel.MODIFIER
                    && operation != OperationReferentiel.SUPPRIMER) {
                throw illisible();
            }
            Object credit = charge.get("creditInitial");
            Object motif = charge.get("motif");
            return new DemandeLigneEvent(
                    operation,
                    uuid(charge, "exerciceId"),
                    uuid(charge, "structureId"),
                    uuid(charge, "elementId"),
                    uuid(charge, "natureId"),
                    uuid(charge, "sourceId"),
                    // La charge relue du JSON rend un Integer, un Long ou un Double selon la valeur.
                    credit == null ? null : new BigDecimal(credit.toString()).longValueExact(),
                    motif == null ? null : motif.toString());
        } catch (IllegalArgumentException | NullPointerException | ArithmeticException e) {
            throw illisible();
        }
    }

    private static void ajouter(Map<String, Object> charge, String cle, UUID valeur) {
        if (valeur != null) {
            charge.put(cle, valeur.toString());
        }
    }

    private static UUID uuid(Map<String, Object> charge, String cle) {
        Object valeur = charge.get(cle);
        return valeur == null ? null : UUID.fromString(valeur.toString());
    }

    private static RequeteInvalideException illisible() {
        return new RequeteInvalideException("DEMANDE_ILLISIBLE",
                "La demande ne décrit pas lisiblement l'opération à appliquer à la ligne budgétaire.");
    }
}
