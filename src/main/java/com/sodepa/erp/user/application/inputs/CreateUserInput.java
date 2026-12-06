package com.sodepa.erp.user.application.inputs;

import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.Set;

/**
 * Données d'entrée pour créer un utilisateur.
 */
public record CreateUserInput(
        String username,
        String nom,
        String prenom,
        String email,
        Set<String> telephones,
        LocalDate finAcces,
        MultipartFile photoProfile
) {
}
