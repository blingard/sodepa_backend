package com.sodepa.erp.authorisation.presentation.responses;

import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Demande de création ou de modification d'un profil fonctionnel, avec ce que
 * le valideur doit voir pour décider (#221).
 *
 * <p>
 * Le format des demandes d'attribution ({@link DemandeProfilOutput}) ne portait
 * ni les permissions proposées, ni le MFA, ni le plafond : le valideur
 * approuvait sans voir ce qu'il approuvait, ce qui vidait le contrôle à
 * quatre yeux de son sens. Il voit désormais la fiche proposée, la fiche en
 * vigueur, les permissions gagnées et perdues, et le nombre de personnes que
 * la modification touche.
 * </p>
 *
 * <p>
 * Si la charge ne se relit plus, {@code proposition} est absente : la demande
 * reste listée pour pouvoir être rejetée.
 * </p>
 *
 * @param id                   identifiant de la demande, à passer à {@code validate_or_reject}
 * @param entityName           toujours {@code PROFIL_FONCTIONNEL}
 * @param entityPk             identifiant du profil (dérivé du code pour une création)
 * @param checkerOperationType {@code CREATE} ou {@code UPDATE}, selon l'état à la soumission
 * @param codeProfil           code du profil visé
 * @param makerId              identifiant de l'auteur
 * @param auteurNom            prénom et nom de l'auteur, s'il est retrouvé
 * @param createdAt            date de soumission
 * @param expiredAt            au-delà, la demande ne se décide plus
 * @param proposition          fiche telle qu'elle sera après validation
 * @param actuel               fiche en vigueur aujourd'hui, absente si le profil n'existe pas
 * @param permissionsAjoutees  permissions que les porteurs gagneront
 * @param permissionsRetirees  permissions que les porteurs perdront
 * @param porteursDirects      comptes hors employé qui portent le profil nommément
 * @param titulairesPostes     employés qui le reçoivent par un poste qu'ils occupent
 * @param delegataires         employés qui le reçoivent par une délégation en cours
 */
public record DemandeProfilFonctionnelOutput(
        UUID id,
        MakerCheckerEntityName entityName,
        String entityPk,
        MakerCheckerOperationType checkerOperationType,
        String codeProfil,
        String makerId,
        String auteurNom,
        Instant createdAt,
        Instant expiredAt,
        FicheProfilFonctionnel proposition,
        FicheProfilFonctionnel actuel,
        List<String> permissionsAjoutees,
        List<String> permissionsRetirees,
        int porteursDirects,
        int titulairesPostes,
        int delegataires,
        /** Doublon maintenu par l'auteur (motif, ressemblances) ; absent s'il n'en a signalé aucun. */
        com.sodepa.erp.workflow.presentation.responses.DoublonSignaleResponse doublonSignale
) {
}
