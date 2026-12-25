package com.sodepa.erp.user.infrastructure.adapter.circuit;

import com.sodepa.erp.user.infrastructure.adapter.regles.RegleCreationUser;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.user.application.inputs.CreateUserInput;
import com.sodepa.erp.user.infrastructure.adapter.UserAdapter;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Set;

/**
 * Création d'un compte hors employé par une étape de circuit : la création est
 * celle d'une demande acceptée (Keycloak, mot de passe provisoire). Le compte
 * d'un employé naît de son recrutement, jamais d'ici.
 */
@Component
@RequiredArgsConstructor
public class UserCreateurCircuit
        implements CreateurEntite<UserCreateurCircuit.CreationUserCircuit> {

    public record CreationUserCircuit(
            @NotBlank @Size(max = 100) String nom,
            @NotBlank @Size(max = 100) String prenom,
            @NotBlank @Email @Size(max = 150) String email,
            @NotBlank @Size(max = 50) String telephone,
            @NotNull LocalDate finAcces
    ) {
    }

    private final UserAdapter userAdapter;
    private final RegleCreationUser regleUser;

    @Override
    public String type() {
        return "USER";
    }

    @Override
    public Class<CreationUserCircuit> formulaire() {
        return CreationUserCircuit.class;
    }

    /**
     * Même contrôle que l'API : fin d'accès future, compte de même e-mail
     * (doublon certain). L'identifiant de connexion est attribué à la création.
     */
    @Override
    public RegleDeCreation<CreationUserCircuit> regle() {
        return regleUser.pour(UserCreateurCircuit::entree);
    }

    @Override
    public String creer(CreationUserCircuit f, ContexteCreation contexte) {
        return userAdapter.creerDepuisCircuit(entree(f), contexte.makerId()).toString();
    }

    private static CreateUserInput entree(CreationUserCircuit f) {
        return new CreateUserInput(f.nom().trim(), f.prenom().trim(), f.email().trim(),
                Set.of(f.telephone().trim()), f.finAcces(), null);
    }
}
