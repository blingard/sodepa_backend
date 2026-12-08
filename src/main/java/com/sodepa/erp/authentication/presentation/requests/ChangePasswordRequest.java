package com.sodepa.erp.authentication.presentation.requests;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.sodepa.erp.share.password.StrongPassword;
import com.sodepa.erp.share.password.StrongPasswordSubject;

/**
 * Changement de mot de passe de l'utilisateur connecté.
 *
 * <p>La politique {@code @StrongPassword} est posée sur le type et non sur le
 * paramètre du contrôleur : sur le paramètre, un mot de passe faible rendait
 * 500 au lieu de 400 (#223).</p>
 */
@StrongPassword
public record ChangePasswordRequest (
    @JsonAlias("newPassword")
    String password,
    String currentPassword
) implements StrongPasswordSubject {
    public ChangePasswordRequest(String password) {
        this(password, null);
    }
}
