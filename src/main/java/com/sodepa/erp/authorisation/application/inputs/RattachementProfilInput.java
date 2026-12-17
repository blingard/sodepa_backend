package com.sodepa.erp.authorisation.application.inputs;

import java.util.UUID;

/**
 * Rattachement d'un profil fonctionnel à un poste, tel que le contrôle sa
 * règle de création.
 *
 * @param posteId    poste qui reçoit le profil
 * @param codeProfil code du profil rattaché
 */
public record RattachementProfilInput(UUID posteId, String codeProfil) {
}
