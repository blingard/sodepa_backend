package com.sodepa.erp.user.application.outputs;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Demande de remise d'un mot de passe provisoire à un compte sensible, telle
 * que le second administrateur la tranche (#224).
 *
 * @param id                   identifiant de la demande, à passer à {@code validate_or_reject}
 * @param compteId             compte visé
 * @param username             nom d'utilisateur du compte
 * @param nomComplet           prénom et nom du titulaire
 * @param courrielConnu        le compte a une adresse : validé, le mot de passe part au titulaire
 *                             par courriel ; sinon il est affiché au valideur, qui le transmet
 * @param permissionsSensibles ce qui rend le compte sensible, d'après ses droits actuels
 * @param makerId              auteur de la demande
 * @param auteurNom            prénom et nom de l'auteur
 * @param createdAt            date de la demande
 * @param expiredAt            date d'expiration de la demande
 */
public record DemandeRemiseMotDePasseOutput(
        UUID id,
        UUID compteId,
        String username,
        String nomComplet,
        boolean courrielConnu,
        List<String> permissionsSensibles,
        String makerId,
        String auteurNom,
        Instant createdAt,
        Instant expiredAt
) {
}
