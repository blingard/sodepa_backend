package com.sodepa.erp.user.application.outputs;

import java.util.List;

/**
 * Résultat de la fin de l'initialisation.
 *
 * @param comptesDesactives comptes racines désactivés par l'action (vide s'ils l'étaient déjà)
 */
public record FinInitialisationOutput(List<String> comptesDesactives) {}
