package com.sodepa.erp.authorisation.presentation.requests;

import com.sodepa.erp.utils.Permissions;
import jakarta.validation.constraints.NotBlank;

import java.math.BigDecimal;
import java.util.Set;

/**
 * Demande de création ou de modification d'un profil fonctionnel soumise au circuit
 * workflow / maker-checker (#217, CRIT-01).
 * <p>
 * Aucun identifiant technique {@code id} n'est accepté depuis le client : le profil cible
 * est résolu exclusivement par son {@code code} métier normalisé.
 * <p>
 * Sans {@code code}, la demande crée un profil : son code ({@code PF-AAAA-NNNN})
 * est attribué à la validation, et {@code motifDoublon} maintient la création
 * quand un profil de même libellé existe ou attend sa validation. Avec un
 * {@code code}, elle modifie le profil existant qui le porte.
 */
public record DemandeProfilFonctionnelRequest(
        String code,
        @NotBlank(message = "Le libellé du profil fonctionnel est obligatoire.")
        String libelle,
        String description,
        BigDecimal plafondEngagementFcfa,
        boolean mfaRequis,
        Set<Permissions> permissions,
        @jakarta.validation.constraints.Size(max = 1000, message = "Le motif ne doit pas dépasser 1 000 caractères.")
        String motifDoublon
) {
}
