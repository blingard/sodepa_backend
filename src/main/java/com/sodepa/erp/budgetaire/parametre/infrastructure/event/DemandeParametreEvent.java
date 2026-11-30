package com.sodepa.erp.budgetaire.parametre.infrastructure.event;

import com.sodepa.erp.budgetaire.commun.OperationReferentiel;
import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.CodeParametre;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Charge utile d'une demande portant sur un paramètre : programmer une valeur
 * datée, ou annuler une valeur pas encore en vigueur.
 *
 * <p>
 * L'identifiant de la valeur est fixé dès la demande : l'accusé de soumission
 * le rend, et la valeur créée à la validation le reprend. La valeur et la date
 * voyagent en texte, le moteur maker-checker stockant la charge en JSON.
 * </p>
 *
 * @param operation     {@link OperationReferentiel#PROGRAMMER} ou {@link OperationReferentiel#ANNULER}
 * @param code          paramètre visé
 * @param valeurId      valeur créée (programmation) ou annulée (annulation)
 * @param valeur        nouvelle valeur (programmation)
 * @param dateEffet     date d'effet (programmation)
 * @param acteReference acte qui fonde la valeur (programmation)
 * @param motif         motif (annulation)
 */
public record DemandeParametreEvent(
        OperationReferentiel operation,
        CodeParametre code,
        UUID valeurId,
        BigDecimal valeur,
        LocalDate dateEffet,
        String acteReference,
        String motif
) {

    public static DemandeParametreEvent programmation(CodeParametre code, UUID valeurId, BigDecimal valeur,
                                                      LocalDate dateEffet, String acteReference) {
        return new DemandeParametreEvent(OperationReferentiel.PROGRAMMER, code, valeurId, valeur, dateEffet,
                acteReference, null);
    }

    public static DemandeParametreEvent annulation(CodeParametre code, UUID valeurId, String motif) {
        return new DemandeParametreEvent(OperationReferentiel.ANNULER, code, valeurId, null, null, null, motif);
    }

    public Map<String, Object> versCharge() {
        Map<String, Object> charge = new LinkedHashMap<>();
        charge.put("operation", operation.name());
        charge.put("code", code.name());
        charge.put("valeurId", valeurId.toString());
        if (valeur != null) {
            charge.put("valeur", valeur.toPlainString());
        }
        if (dateEffet != null) {
            charge.put("dateEffet", dateEffet.toString());
        }
        if (acteReference != null) {
            charge.put("acteReference", acteReference);
        }
        if (motif != null) {
            charge.put("motif", motif);
        }
        return charge;
    }

    public static DemandeParametreEvent depuisCharge(Map<String, Object> charge) {
        if (charge == null) {
            throw illisible();
        }
        try {
            OperationReferentiel operation = OperationReferentiel.valueOf(texte(charge, "operation"));
            if (operation != OperationReferentiel.PROGRAMMER && operation != OperationReferentiel.ANNULER) {
                throw illisible();
            }
            String valeur = texte(charge, "valeur");
            String dateEffet = texte(charge, "dateEffet");
            return new DemandeParametreEvent(
                    operation,
                    CodeParametre.valueOf(texte(charge, "code")),
                    UUID.fromString(texte(charge, "valeurId")),
                    valeur == null ? null : new BigDecimal(valeur),
                    dateEffet == null ? null : LocalDate.parse(dateEffet),
                    texte(charge, "acteReference"),
                    texte(charge, "motif"));
        } catch (RuntimeException e) {
            throw illisible();
        }
    }

    private static String texte(Map<String, Object> charge, String cle) {
        Object valeur = charge.get(cle);
        return valeur == null ? null : valeur.toString();
    }

    private static RequeteInvalideException illisible() {
        return new RequeteInvalideException("DEMANDE_ILLISIBLE",
                "La demande ne décrit pas lisiblement l'opération à appliquer au paramètre.");
    }
}
