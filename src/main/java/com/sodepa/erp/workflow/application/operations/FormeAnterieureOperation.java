package com.sodepa.erp.workflow.application.operations;

import java.util.List;

/**
 * Forme antérieure des arguments d'une opération {@link SousCircuit}, que
 * portent encore des demandes soumises avant que sa signature ne change.
 *
 * <p>Une demande garde ses arguments tels qu'ils étaient à la soumission.
 * Quand leur nombre ne correspond plus à la méthode, le catalogue cherche une
 * forme antérieure déclarée pour l'opération, de ce nombre d'arguments, et
 * exécute la méthode avec les arguments convertis ; sans elle, la demande ne
 * peut qu'être rejetée ({@code OPERATION_MODIFIEE}).</p>
 */
public interface FormeAnterieureOperation {

    /** Code de l'opération ({@link SousCircuit#operation()}). */
    String operation();

    /** Nombre d'arguments de la forme antérieure. */
    int nombreArguments();

    /**
     * Arguments de la forme actuelle, en valeurs JSON (cartes, listes,
     * chaînes), tirés de ceux de la forme antérieure.
     */
    List<Object> convertir(List<?> anterieurs);
}
