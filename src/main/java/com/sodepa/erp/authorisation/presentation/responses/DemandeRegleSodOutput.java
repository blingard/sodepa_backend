package com.sodepa.erp.authorisation.presentation.responses;

import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;

import java.time.Instant;
import java.util.UUID;

/**
 * Demande de création ou de modification d'une règle de séparation des tâches,
 * avec la règle proposée et la règle en vigueur (#221) : le valideur voit
 * quels éléments deviennent incompatibles, et si la règle reste bloquante.
 *
 * <p>
 * Si la charge ne se relit plus, {@code proposition} est absente : la demande
 * reste listée pour pouvoir être rejetée.
 * </p>
 *
 * @param id                   identifiant de la demande, à passer à {@code validate_or_reject}
 * @param entityName           toujours {@code REGLE_SOD}
 * @param entityPk             identifiant de la règle (dérivé du code pour une création)
 * @param checkerOperationType {@code CREATE} ou {@code UPDATE}, selon l'état à la soumission
 * @param codeRegle            code de la règle visée
 * @param makerId              identifiant de l'auteur
 * @param auteurNom            prénom et nom de l'auteur, s'il est retrouvé
 * @param createdAt            date de soumission
 * @param expiredAt            au-delà, la demande ne se décide plus
 * @param proposition          règle telle qu'elle sera après validation
 * @param actuel               règle en vigueur aujourd'hui, absente si elle n'existe pas
 * @param doublonSignale       doublon maintenu par l'auteur (motif, ressemblances) ; absent sinon
 */
public record DemandeRegleSodOutput(
        UUID id,
        MakerCheckerEntityName entityName,
        String entityPk,
        MakerCheckerOperationType checkerOperationType,
        String codeRegle,
        String makerId,
        String auteurNom,
        Instant createdAt,
        Instant expiredAt,
        FicheRegleSod proposition,
        FicheRegleSod actuel,
        com.sodepa.erp.workflow.presentation.responses.DoublonSignaleResponse doublonSignale
) {
}
