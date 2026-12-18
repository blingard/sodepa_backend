package com.sodepa.erp.authorisation.presentation.responses;

import com.sodepa.erp.authorisation.application.OperationProfil;
import com.sodepa.erp.utils.MakerCheckerEntityName;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Demande en attente sur les profils d'un compte ou d'un poste (#208), avec ce
 * que le valideur doit voir pour décider : qui reçoit ou perd quel profil, et
 * jusqu'à quand.
 *
 * <p>Si la charge ne se relit plus (compte, poste ou profil supprimé), les
 * champs correspondants sont absents : la demande reste listée pour pouvoir
 * être rejetée.</p>
 *
 * @param id             identifiant de la demande, à passer à {@code validate_or_reject}
 * @param entityName     {@code PROFIL_COMPTE} ou {@code PROFIL_POSTE}
 * @param operation      attribuer, retirer, rattacher ou détacher
 * @param objetId        compte ou poste visé
 * @param compteUsername identifiant de connexion du compte visé (profils d'un compte)
 * @param compteNom      prénom et nom du compte visé
 * @param posteCode      code du poste visé (profils d'un poste)
 * @param posteIntitule  intitulé du poste visé
 * @param codeProfil     profil concerné
 * @param libelleProfil  libellé du profil
 * @param dateFin        terme demandé pour une attribution ; sans terme, la fin d'accès du compte
 * @param affectationId  attribution visée par un retrait
 * @param makerId        identifiant de l'auteur
 * @param auteurNom      prénom et nom de l'auteur, s'il est retrouvé
 * @param createdAt      date de soumission
 * @param expiredAt      au-delà, la demande ne se décide plus
 * @param doublonSignale doublon maintenu par l'auteur (motif, ressemblances) ; absent sinon
 */
public record DemandeProfilOutput(
        UUID id,
        MakerCheckerEntityName entityName,
        OperationProfil operation,
        UUID objetId,
        String compteUsername,
        String compteNom,
        String posteCode,
        String posteIntitule,
        String codeProfil,
        String libelleProfil,
        LocalDate dateFin,
        UUID affectationId,
        String makerId,
        String auteurNom,
        Instant createdAt,
        Instant expiredAt,
        com.sodepa.erp.workflow.presentation.responses.DoublonSignaleResponse doublonSignale
) {
}
