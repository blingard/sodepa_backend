package com.sodepa.erp.authorisation.presentation.requests;

import jakarta.validation.constraints.NotBlank;

/**
 * Demande de création ou de mise à jour d'une règle de séparation des tâches (SoD)
 * soumise au circuit workflow / maker-checker (#217, HIGH-01).
 * <p>
 * Aucun identifiant technique {@code id} n'est accepté depuis le client : la règle cible
 * est résolue exclusivement par son {@code codeRegle} normalisé.
 */
public record DemandeRegleSodRequest(
        @NotBlank(message = "Le code de la règle SoD est obligatoire.")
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
        boolean bloquant
) {
}
