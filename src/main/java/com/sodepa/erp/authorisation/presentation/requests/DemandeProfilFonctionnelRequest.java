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
 */
public record DemandeProfilFonctionnelRequest(
        @NotBlank(message = "Le code du profil fonctionnel est obligatoire.")
        String code,
        @NotBlank(message = "Le libellé du profil fonctionnel est obligatoire.")
        String libelle,
        String description,
        BigDecimal plafondEngagementFcfa,
        boolean mfaRequis,
        Set<Permissions> permissions
) {
}
