package com.sodepa.erp.authentication.presentation.requests;

import com.sodepa.erp.share.password.StrongPassword;
import com.sodepa.erp.share.password.StrongPasswordSubject;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Définition du premier mot de passe d'un compte créé avec un mot de passe
 * provisoire (#219).
 *
 * <p>{@link #password()} désigne le nouveau mot de passe : c'est lui que la
 * politique {@code @StrongPassword} contrôle, pas le provisoire. La contrainte
 * est posée sur le type et non sur le paramètre du contrôleur : sur le
 * paramètre, Spring échoue à rattacher la violation (500 au lieu de 400).</p>
 *
 * @param username             nom d'utilisateur
 * @param motDePasseProvisoire mot de passe reçu à la création du compte
 * @param nouveauMotDePasse    mot de passe choisi par l'utilisateur
 */
@StrongPassword
public record PremierMotDePasseRequest(
        @NotBlank(message = "USERNAME_LENGHT_NOT_VALID")
        @Size(min = 3, max = 150, message = "USERNAME_LENGHT_NOT_VALID")
        String username,
        @NotBlank(message = "PASSWORD_LENGHT_NOT_VALID")
        @Size(max = 128, message = "PASSWORD_LENGHT_NOT_VALID")
        String motDePasseProvisoire,
        @NotBlank(message = "PASSWORD_LENGHT_NOT_VALID")
        String nouveauMotDePasse
) implements StrongPasswordSubject {

    @Override
    public String password() {
        return nouveauMotDePasse;
    }

    /** Ni l'un ni l'autre mot de passe ne doit finir dans un journal. */
    @Override
    public String toString() {
        return "PremierMotDePasseRequest[username=" + username + "]";
    }
}
