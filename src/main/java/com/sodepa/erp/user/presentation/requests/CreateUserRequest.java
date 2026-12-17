package com.sodepa.erp.user.presentation.requests;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.Set;

/**
 * Requête de création d'un compte hors employé (consultant, auditeur) : le
 * compte d'un employé naît de son recrutement, jamais d'ici (RG-HAB-003).
 * <p>
 * Pas de permissions : le compte reçoit ses droits par des profils, attribués
 * une fois le compte créé. La fin d'accès est obligatoire et future (RG-HAB-010).
 * </p>
 * <p>
 * L'identifiant de connexion n'est pas saisi : il est attribué à la création
 * réelle, {@code prénom.nom} en minuscules sans accents, suivi d'un numéro
 * s'il est déjà pris. L'e-mail est unique : un compte de même e-mail est refusé.
 * </p>
 */
public record CreateUserRequest(
        @NotBlank String nom,
        @NotBlank String prenom,
        @Email @NotBlank String email,
        @NotEmpty Set<String> telephones,
        @NotNull @Future(message = "La fin d'accès doit être postérieure à aujourd'hui.") LocalDate finAcces
) {
}
