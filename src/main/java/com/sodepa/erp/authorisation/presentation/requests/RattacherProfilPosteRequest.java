package com.sodepa.erp.authorisation.presentation.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Demande de rattachement d'un profil fonctionnel à un poste.
 *
 * @param codeProfil code du profil, par exemple {@code PROFIL_DAF_VALIDATION}
 */
public record RattacherProfilPosteRequest(
        @NotBlank(message = "Le code du profil est obligatoire.")
        @Size(max = 60, message = "Le code du profil ne dépasse pas 60 caractères.")
        String codeProfil) {
}
