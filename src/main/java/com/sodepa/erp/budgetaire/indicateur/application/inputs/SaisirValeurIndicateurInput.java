package com.sodepa.erp.budgetaire.indicateur.application.inputs;

import java.math.BigDecimal;
import java.util.UUID;

/** @param indicateur libellé de l'indicateur dans la fiche de l'élément */
public record SaisirValeurIndicateurInput(Integer annee, Integer trimestre, UUID elementId, String indicateur,
                                          BigDecimal valeur, String commentaire) {
}
