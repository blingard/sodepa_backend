package com.sodepa.erp.user.application.outputs;

/**
 * Mot de passe provisoire remis à un compte jamais activé (#219), affiché une
 * seule fois à l'administrateur qui le transmet au titulaire.
 *
 * @param username             nom d'utilisateur du compte
 * @param motDePasseProvisoire mot de passe à remplacer à la première connexion
 */
public record MotDePasseProvisoireOutput(String username, String motDePasseProvisoire) {

    /** Le mot de passe ne doit finir dans aucun journal. */
    @Override
    public String toString() {
        return "MotDePasseProvisoireOutput[username=" + username + "]";
    }
}
