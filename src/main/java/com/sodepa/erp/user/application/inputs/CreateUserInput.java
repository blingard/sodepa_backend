package com.sodepa.erp.user.application.inputs;

import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.Set;

/**
 * Données d'entrée pour créer un utilisateur. L'identifiant de connexion
 * ({@code prénom.nom}) n'est pas saisi : il est attribué à la création réelle.
 */
public record CreateUserInput(
        String nom,
        String prenom,
        String email,
        Set<String> telephones,
        LocalDate finAcces,
        MultipartFile photoProfile
) {
}
