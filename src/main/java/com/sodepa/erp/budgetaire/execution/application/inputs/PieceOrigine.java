package com.sodepa.erp.budgetaire.execution.application.inputs;

/**
 * Pièce qui justifie une opération : le module qui l'a émise, son type et sa
 * référence, par exemple {@code ACHATS / DEMANDE_ACQUISITION / DA-2027-0042}.
 * L'historique d'une ligne (US-BUD-114) la cite pour chaque mouvement.
 */
public record PieceOrigine(String module, String type, String reference) {
}
