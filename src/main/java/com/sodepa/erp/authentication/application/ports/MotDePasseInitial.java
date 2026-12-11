package com.sodepa.erp.authentication.application.ports;

import java.util.Objects;

/**
 * Mot de passe posé à la création d'un compte Keycloak (#219).
 *
 * <p>Provisoire pour un compte créé par l'ERP (recrutement, écran Comptes) :
 * Keycloak impose alors de le remplacer avant toute connexion (HIGH-02,
 * #217). Définitif pour un compte semé au démarrage (décision D2), sans quoi
 * chaque purge rendrait l'environnement de développement et l'AQA
 * inutilisables.</p>
 *
 * <p>{@link #toString()} masque la valeur : ce record passe dans des
 * journaux d'erreur.</p>
 *
 * @param valeur    le mot de passe en clair, jamais enregistré par l'ERP
 * @param provisoire vrai si Keycloak doit exiger son remplacement
 */
public record MotDePasseInitial(String valeur, boolean provisoire) {

    public MotDePasseInitial {
        Objects.requireNonNull(valeur, "valeur");
    }

    /** Mot de passe à remplacer avant la première connexion. */
    public static MotDePasseInitial provisoire(String valeur) {
        return new MotDePasseInitial(valeur, true);
    }

    /** Mot de passe utilisable tel quel (comptes semés). */
    public static MotDePasseInitial definitif(String valeur) {
        return new MotDePasseInitial(valeur, false);
    }

    @Override
    public String toString() {
        return "MotDePasseInitial[valeur=***, provisoire=" + provisoire + "]";
    }
}
