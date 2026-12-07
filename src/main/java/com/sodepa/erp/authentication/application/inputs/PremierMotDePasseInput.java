package com.sodepa.erp.authentication.application.inputs;

/**
 * Données d'entrée de la définition du premier mot de passe (#219).
 */
public record PremierMotDePasseInput(
        String username,
        String motDePasseProvisoire,
        String nouveauMotDePasse
) {

    /** Ni l'un ni l'autre mot de passe ne doit finir dans un journal. */
    @Override
    public String toString() {
        return "PremierMotDePasseInput[username=" + username + "]";
    }
}
