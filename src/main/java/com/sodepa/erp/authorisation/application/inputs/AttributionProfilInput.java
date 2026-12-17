package com.sodepa.erp.authorisation.application.inputs;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Attribution d'un profil fonctionnel à un compte hors employé, telle que la
 * contrôle sa règle de création.
 *
 * @param utilisateurId           compte qui reçoit le profil
 * @param codeProfil              code du profil attribué
 * @param uniteOrganisationnelleId périmètre d'unité, facultatif
 * @param codeMagasinOuSite       périmètre de site, facultatif
 * @param exerciceAutorise        exercice autorisé, facultatif
 * @param dateFin                 terme de l'attribution, facultatif
 */
public record AttributionProfilInput(
        UUID utilisateurId,
        String codeProfil,
        UUID uniteOrganisationnelleId,
        String codeMagasinOuSite,
        Integer exerciceAutorise,
        LocalDate dateFin
) {
}
