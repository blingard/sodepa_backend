package com.sodepa.erp.authorisation.presentation.requests;

import jakarta.validation.constraints.NotBlank;

/**
 * Demande de création ou de mise à jour d'une règle de séparation des tâches (SoD)
 * soumise au circuit workflow / maker-checker (#217, HIGH-01).
 * <p>
 * Aucun identifiant technique {@code id} n'est accepté depuis le client : la règle cible
 * est résolue exclusivement par son {@code codeRegle} normalisé.
 * <p>
 * Sans {@code codeRegle}, la demande crée une règle : son code ({@code RS-AAAA-NNNN})
 * est attribué à la validation, et {@code motifDoublon} maintient la création
 * quand une règle de même type sur les mêmes éléments existe ou attend sa
 * validation. Avec un {@code codeRegle}, elle modifie la règle existante qui le porte.
 */
public record DemandeRegleSodRequest(
        String codeRegle,
        @NotBlank(message = "Le libellé de la règle SoD est obligatoire.")
        String libelle,
        String typeIncompatibilite,
        @NotBlank(message = "L'élément A de la règle SoD est obligatoire.")
        String elementA,
        @NotBlank(message = "L'élément B de la règle SoD est obligatoire.")
        String elementB,
        String regleGestionRef,
        String risqueMetier,
        boolean bloquant,
        @jakarta.validation.constraints.Size(max = 1000, message = "Le motif ne doit pas dépasser 1 000 caractères.")
        String motifDoublon
) {
}
