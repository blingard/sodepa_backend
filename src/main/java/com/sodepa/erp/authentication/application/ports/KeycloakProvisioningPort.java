package com.sodepa.erp.authentication.application.ports;

import java.util.Map;
import java.util.UUID;

/**
 * Port interface for Keycloak user provisioning and administration operations.
 */
public interface KeycloakProvisioningPort {

    /**
     * Crée un compte Keycloak.
     *
     * @param id          identifiant ERP du compte, gardé en attribut Keycloak
     * @param username    nom d'utilisateur
     * @param email       adresse électronique
     * @param firstName   prénom
     * @param lastName    nom
     * @param active      vrai si le compte peut se connecter
     * @param motDePasse  mot de passe initial : provisoire pour un compte créé
     *                    par l'ERP, définitif pour un compte semé (#219)
     * @return l'identifiant Keycloak du compte
     */
    UUID createKeycloakUser(UUID id, String username, String email, String firstName, String lastName,
                            boolean active, MotDePasseInitial motDePasse);

    /**
     * Dit si le compte attend encore la définition de son mot de passe, c'est-à-dire
     * si Keycloak exige l'action {@code UPDATE_PASSWORD} (#219).
     *
     * @param iamId identifiant Keycloak du compte
     */
    boolean motDePasseADefinir(String iamId);

    /**
     * Remplace le mot de passe provisoire d'un compte jamais activé (courriel
     * perdu, compte sans adresse). Le nouveau reste provisoire.
     *
     * @param iamId      identifiant Keycloak du compte
     * @param motDePasse nouveau mot de passe provisoire
     */
    void remettreMotDePasseProvisoire(String iamId, String motDePasse);

    /**
     * Changes/resets the password of a user in Keycloak.
     * 
     * @param userId      the user unique identifier (Keycloak sub / ID)
     * @param newPassword the new password
     */
    void changePassword(String userId, String newPassword);

    /**
     * Active ou désactive un utilisateur dans Keycloak.
     *
     * @param username le nom d'utilisateur Keycloak
     * @param active   vrai pour activer, faux pour désactiver
     */
    void setUserActive(String username, boolean active);

    /**
     * Remplace l'adresse e-mail d'un utilisateur dans Keycloak, marquée
     * vérifiée : c'est l'adresse professionnelle que l'ERP lui attribue.
     *
     * @throws IllegalStateException si l'utilisateur est introuvable ou si
     *         Keycloak refuse : l'ERP ne change alors pas l'adresse de son côté
     */
    default void changerEmail(String username, String email) {
        throw new UnsupportedOperationException("Changement d'adresse non pris en charge par ce fournisseur d'identité.");
    }

    /**
     * Supprime un utilisateur de Keycloak par son nom d'utilisateur.
     *
     * @param username le nom d'utilisateur Keycloak
     */
    void deleteKeycloakUser(String username);

    /**
     * Purge tous les utilisateurs de Keycloak dans le realm courant.
     */
    void purgeAllKeycloakUsers();

}
