package com.sodepa.erp.budgetaire.parametre.application.inputs;

import java.util.UUID;

/**
 * Annulation d'une valeur pas encore en vigueur.
 *
 * @param code     code du paramètre, tel qu'il figure dans l'URL
 * @param valeurId valeur à annuler
 * @param motif    motif, obligatoire
 */
public record AnnulerValeurInput(String code, UUID valeurId, String motif) {
}
