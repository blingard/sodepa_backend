package com.sodepa.erp.authentication.infrastructure.adapter;

import com.sodepa.erp.authentication.application.inputs.LoginInput;
import com.sodepa.erp.authentication.application.inputs.LogoutInput;
import com.sodepa.erp.authentication.application.inputs.RefreshInput;
import com.sodepa.erp.authentication.application.outputs.SessionOutput;
import com.sodepa.erp.share.GlobalConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.representations.idm.CredentialRepresentation;
import org.keycloak.representations.idm.UserRepresentation;
import org.keycloak.representations.idm.UserSessionRepresentation;
import jakarta.ws.rs.core.Response;
import com.sodepa.erp.authentication.application.ports.KeycloakProvisioningPort;
import com.sodepa.erp.authentication.application.ports.MotDePasseInitial;
import com.sodepa.erp.share.erreurs.AuthentificationIndisponibleException;
import com.sodepa.erp.share.erreurs.IdentifiantsRefusesException;
import com.sodepa.erp.share.erreurs.MotDePasseADefinirException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Adaptateur d'infrastructure pour l'authentification via Keycloak.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuthenticationAdapter implements KeycloakProvisioningPort {

    private final Keycloak keycloak;
    private final RestTemplate restTemplate;

    @Value("${keycloak.admin.server-url}")
    private String serverUrl;

    @Value("${keycloak.admin.realm}")
    private String realm;

    @Value("${keycloak.admin.client-id}")
    private String clientId;

    @Value("${keycloak.admin.client-secret}")
    private String clientSecret;

    /** Action Keycloak qui impose de remplacer un mot de passe provisoire. */
    static final String ACTION_MOT_DE_PASSE = "UPDATE_PASSWORD";

    /**
     * Ce que Keycloak répond, dans {@code error_description}, au grant d'un
     * compte dont une action requise reste à faire : ici, définir son mot de
     * passe. Il ne le dit qu'après avoir vérifié le mot de passe.
     */
    static final String COMPTE_NON_FINALISE = "Account is not fully set up";

    /**
     * Authentifie l'utilisateur.
     * @param input les données de connexion
     * @return la réponse contenant les jetons
     */
    public Map<String, Object> login(LoginInput input) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add(GlobalConstants.CLIENT_ID, clientId);
        body.add(GlobalConstants.CLIENT_SECRET, clientSecret);
        body.add(GlobalConstants.GRANT_TYPE, GlobalConstants.PASSWORD);
        body.add(GlobalConstants.USERNAME, input.username());
        body.add(GlobalConstants.PASSWORD, input.password());

        HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(body, headers);
        String url = serverUrl + "/realms/" + realm + "/protocol/openid-connect/token";

        return demanderJetons(url, request, "connexion de " + input.username(), true);
    }

    /**
     * Définit le premier mot de passe d'un compte créé avec un mot de passe
     * provisoire, puis ouvre sa session (#219).
     *
     * <p>Route publique : l'utilisateur n'a pas encore de jeton. Le mot de passe
     * provisoire tient lieu de preuve, et Keycloak le vérifie : seul le refus
     * « compte non finalisé », qu'il ne rend qu'au bon mot de passe, autorise la
     * suite. Un compte déjà activé est refusé comme un mauvais mot de passe :
     * sans quoi cette route permettrait de changer le mot de passe de n'importe
     * quel compte dont on connaît le mot de passe actuel, sans session.</p>
     *
     * @return les jetons de la session ouverte avec le nouveau mot de passe
     */
    public Map<String, Object> premierMotDePasse(String username, String motDePasseProvisoire,
                                                 String nouveauMotDePasse) {
        if (nouveauMotDePasse.equals(motDePasseProvisoire)) {
            throw new RequeteInvalideException("MOT_DE_PASSE_INCHANGE",
                    "Le nouveau mot de passe doit différer du mot de passe provisoire.");
        }
        try {
            Map<String, Object> jetons = login(new LoginInput(username, motDePasseProvisoire));
            // Le provisoire ouvre une session : le compte est déjà activé.
            fermerSession(jetons);
            log.warn("Premier mot de passe refusé : le compte {} est déjà activé", username);
            throw new IdentifiantsRefusesException();
        } catch (MotDePasseADefinirException attendu) {
            // Le mot de passe provisoire est le bon et reste à remplacer.
        }

        try {
            String iamId = retrouverParNomUtilisateur(username).toString();
            changePassword(iamId, nouveauMotDePasse);
            retirerActionMotDePasse(iamId);
        } catch (RuntimeException e) {
            log.error("Premier mot de passe de {} non enregistré dans Keycloak", username, e);
            throw new AuthentificationIndisponibleException();
        }
        log.info("Premier mot de passe défini pour {}", username);
        return login(new LoginInput(username, nouveauMotDePasse));
    }

    /**
     * Ferme au mieux la session ouverte pour rien par une vérification. Un
     * échec ne change rien au refus : la session expirera d'elle-même.
     */
    private void fermerSession(Map<String, Object> jetons) {
        Object refresh = jetons == null ? null : jetons.get(GlobalConstants.REFRESH_TOKEN);
        if (refresh == null) {
            return;
        }
        try {
            logout(new LogoutInput(refresh.toString()));
        } catch (RuntimeException e) {
            log.debug("Session de vérification non fermée : {}", e.getMessage());
        }
    }

    /**
     * {@code resetPassword} avec {@code temporary=false} retire normalement
     * l'action {@value #ACTION_MOT_DE_PASSE} ; on s'en assure, puisque la
     * connexion qui suit en dépend.
     */
    private void retirerActionMotDePasse(String iamId) {
        var ressource = keycloak.realm(realm).users().get(iamId);
        UserRepresentation compte = ressource.toRepresentation();
        List<String> actions = compte.getRequiredActions();
        if (actions != null && actions.contains(ACTION_MOT_DE_PASSE)) {
            List<String> restantes = new ArrayList<>(actions);
            restantes.remove(ACTION_MOT_DE_PASSE);
            compte.setRequiredActions(restantes);
            ressource.update(compte);
        }
    }

    /**
     * Rafraîchit le jeton.
     * @param input les données de rafraîchissement
     * @return la réponse contenant les nouveaux jetons
     */
    public Map<String, Object> refreshToken(RefreshInput input) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("client_id", clientId);
        body.add("client_secret", clientSecret);
        body.add("grant_type", "refresh_token");
        body.add("refresh_token", input.refreshToken());

        HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(body, headers);
        String url = serverUrl + "/realms/" + realm + "/protocol/openid-connect/token";

        return demanderJetons(url, request, "rafraîchissement de jeton", false);
    }

    /**
     * Appelle le point d'entrée « token » de Keycloak et traduit ses refus.
     *
     * Sans ce filtre, le 401 que Keycloak renvoie sur un mot de passe erroné ou
     * un jeton expiré remonte en {@link HttpClientErrorException}, qu'aucun
     * gestionnaire n'attrape : le client reçoit alors un 500. Un identifiant
     * incorrect devient indistinguable d'une panne, et le front n'a aucun moyen
     * de savoir qu'il doit redemander une connexion.
     *
     * @param url point d'entrée « token » du realm
     * @param request corps du grant, déjà formé
     * @param operation libellé journalisé, pour situer l'échec
     * @param signalerMotDePasseADefinir vrai pour un grant par mot de passe :
     *        un compte au mot de passe provisoire y est signalé à part (403).
     *        Faux pour un rafraîchissement, où ce refus ne peut pas survenir.
     * @return la charge utile des jetons
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> demanderJetons(
            String url, HttpEntity<MultiValueMap<String, String>> request, String operation,
            boolean signalerMotDePasseADefinir) {
        try {
            ResponseEntity<Map> response = restTemplate.postForEntity(url, request, Map.class);
            return (Map<String, Object>) response.getBody();
        } catch (HttpClientErrorException.Unauthorized | HttpClientErrorException.BadRequest e) {
            if (signalerMotDePasseADefinir && compteNonFinalise(e)) {
                log.info("Mot de passe provisoire présenté ({}) : mot de passe à définir", operation);
                throw new MotDePasseADefinirException();
            }
            // Keycloak rend 401 sur `invalid_client` et 400 sur `invalid_grant` :
            // les deux désignent un refus d'authentification, pas une panne.
            log.warn("Échec d'authentification Keycloak ({}) : {}", operation, e.getStatusText());
            throw new IdentifiantsRefusesException();
        } catch (RestClientException e) {
            // Keycloak injoignable, TLS, délai dépassé : là, c'est bien une panne,
            // mais elle mérite un 503 et une trace, pas un 500 muet.
            log.error("Keycloak injoignable ({})", operation, e);
            throw new AuthentificationIndisponibleException();
        }
    }

    /**
     * Vrai si Keycloak a refusé le grant parce qu'une action requise reste à
     * faire (HIGH-02, #217 : définir son mot de passe). Le corps n'est lu que
     * pour cette phrase : il ne remonte jamais au client.
     */
    private static boolean compteNonFinalise(HttpClientErrorException e) {
        String corps = e.getResponseBodyAsString();
        return corps != null && corps.contains(COMPTE_NON_FINALISE);
    }

    /**
     * Déconnecte l'utilisateur.
     * @param input les données de déconnexion
     */
    public void logout(LogoutInput input) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add(GlobalConstants.CLIENT_ID, clientId);
        body.add(GlobalConstants.CLIENT_SECRET, clientSecret);
        body.add(GlobalConstants.REFRESH_TOKEN, input.refreshToken());

        HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(body, headers);
        String url = serverUrl + "/realms/" + realm + "/protocol/openid-connect/logout";

        restTemplate.postForEntity(url, request, String.class);
    }

    /**
     * Liste les sessions actives de l'utilisateur.
     * @param userId l'identifiant de l'utilisateur
     * @return la liste des sessions
     */
    public List<SessionOutput> listSessions(String userId) {
        List<UserSessionRepresentation> sessions = keycloak.realm(realm)
                .users()
                .get(userId)
                .getUserSessions();

        return sessions.stream()
                .map(session -> SessionOutput.builder()
                        .id(session.getId())
                        .username(session.getUsername())
                        .ipAddress(session.getIpAddress())
                        .start(session.getStart())
                        .lastAccess(session.getLastAccess())
                        .clients(session.getClients())
                        .build())
                .toList();
    }

    /**
     * Supprime une session spécifique après vérification qu'elle appartient bien à l'utilisateur appelant.
     */
    public void deleteSessionForUser(String iamId, String sessionId) {
        if (iamId == null || iamId.isBlank() || sessionId == null || sessionId.isBlank()) {
            throw new IllegalArgumentException("Identifiant utilisateur ou session manquant.");
        }
        boolean ownsSession = listSessions(iamId).stream()
                .anyMatch(s -> sessionId.equals(s.id()));
        if (!ownsSession) {
            throw new com.sodepa.erp.share.erreurs.AccesRefuseException(
                    "Vous ne pouvez révoquer que vos propres sessions actives.");
        }
        keycloak.realm(realm).deleteSession(sessionId, false);
    }

    /**
     * Supprime une session spécifique (usage interne).
     * @param sessionId l'identifiant de la session
     */
    public void deleteSession(String sessionId) {
        keycloak.realm(realm).deleteSession(sessionId, false);
    }

    @Override
    public UUID createKeycloakUser(UUID id, String username, String email, String firstName, String lastName,
                                   boolean active, MotDePasseInitial motDePasse) {
        try {
            UserRepresentation kcUser = new UserRepresentation();
            kcUser.setUsername(username);
            kcUser.setLastName(lastName);
            kcUser.setFirstName(firstName);
            kcUser.setEmail(email);
            kcUser.setEmailVerified(true);
            kcUser.setEnabled(active);
            Map<String, List<String>> attributes = new HashMap<>();
            attributes.put(GlobalConstants.USER_ID, List.of(id.toString()));
            kcUser.setAttributes(attributes);

            CredentialRepresentation creds = new CredentialRepresentation();
            creds.setType(CredentialRepresentation.PASSWORD);
            creds.setValue(motDePasse.valeur());
            // HIGH-02 (#217) : un mot de passe provisoire impose à l'utilisateur
            // de définir le sien avant toute connexion. Les comptes semés
            // reçoivent un mot de passe définitif (#219, décision D2).
            creds.setTemporary(motDePasse.provisoire());
            kcUser.setCredentials(List.of(creds));

            try (Response response = keycloak.realm(realm).users().create(kcUser)) {
                if (response.getStatus() >= 400 && response.getStatus() != 409) {
                    String errorMsg = response.readEntity(String.class);
                    log.error("Erreur de création d'utilisateur dans Keycloak: status={}, body={}", response.getStatus(), errorMsg);
                    //TODO: metre en place un mecanisme pour identifier les erreurs de creation d'utilisateur dans keycloak et les remonter correctement pour les administrateurs (dans clickhouse par exemple)
                    throw new RuntimeException(GlobalConstants.ERROR_CREATE_KEYCLOAK_USER);
                }
                if (response.getStatus() == 409) {
                    UUID existant = retrouverParNomUtilisateur(username);
                    realignerIdentifiantLocal(existant, username, id);
                    log.info("Utilisateur déjà présent dans Keycloak, identifiant local réaligné. username: {}", username);
                    return existant;
                }
                UUID createdId = extractCreatedUserId(response, username);
                log.info("Utilisateur créé dans Keycloak avec succès. username: {}", username);
                return createdId;
            }
        } catch (Exception e) {
            log.error("Exception lors de la création de l'utilisateur dans Keycloak: ", e);
            throw new RuntimeException(e.getMessage(), e);
        }
    }

    /**
     * Extrait l'identifiant Keycloak du compte créé, depuis l'en-tête Location.
     *
     * Sur un conflit (409 : le compte existe déjà) Keycloak ne renvoie pas
     * d'en-tête Location. On retrouve alors le compte par son nom
     * d'utilisateur : renvoyer un identifiant de repli inventé donnerait une
     * colonne `iam` qui ne désigne rien.
     */
    private UUID extractCreatedUserId(Response response, String username) {
        URI location = response.getLocation();
        if (location == null) {
            return retrouverParNomUtilisateur(username);
        }
        String path = location.getPath();
        String extractedId = path.substring(path.lastIndexOf('/') + 1);
        try {
            return UUID.fromString(extractedId);
        } catch (IllegalArgumentException e) {
            log.warn("Impossible de parser l'ID retourné par Keycloak dans le header Location: {}", extractedId);
            return retrouverParNomUtilisateur(username);
        }
    }

    /**
     * Fait porter à un compte Keycloak déjà existant l'identifiant local du
     * compte qu'on vient de créer en base.
     * <p>
     * Sans ce réalignement, un rechargement des données (purge puis semis)
     * recrée les comptes en base avec de nouveaux identifiants, tandis que
     * Keycloak garde l'ancien {@code USER_ID} : les jetons émis désignent alors
     * un utilisateur introuvable et toutes les requêtes répondent 401.
     */
    private void realignerIdentifiantLocal(UUID iamId, String username, UUID idLocal) {
        var ressource = keycloak.realm(realm).users().get(iamId.toString());
        UserRepresentation existant = ressource.toRepresentation();
        Map<String, List<String>> attributs = existant.getAttributes() == null
                ? new HashMap<>()
                : new HashMap<>(existant.getAttributes());
        List<String> actuel = attributs.get(GlobalConstants.USER_ID);
        if (actuel != null && actuel.equals(List.of(idLocal.toString()))) {
            return;
        }
        attributs.put(GlobalConstants.USER_ID, List.of(idLocal.toString()));
        existant.setAttributes(attributs);
        ressource.update(existant);
        log.info("USER_ID du compte Keycloak '{}' réaligné sur l'identifiant local.", username);
    }

    /**
     * Retrouve un compte Keycloak par son nom d'utilisateur, en correspondance
     * exacte.
     */
    private UUID retrouverParNomUtilisateur(String username) {
        List<UserRepresentation> trouves =
                keycloak.realm(realm).users().search(username, true);
        if (trouves == null || trouves.isEmpty()) {
            //TODO: metre en place un mecanisme pour identifier les erreurs de creation d'utilisateur dans keycloak et les remonter correctement pour les administrateurs (dans clickhouse par exemple)
            throw new RuntimeException(GlobalConstants.ERROR_KEYCLOAK_USER_NOT_FOUND);
        }
        return UUID.fromString(trouves.get(0).getId());
    }

    public void changePasswordWithCurrentCheck(String userId, String username, String currentPassword, String newPassword) {
        changePasswordWithVerification(userId, username, currentPassword, newPassword);
    }

    public void changePasswordWithVerification(String userId, String username, String currentPassword, String newPassword) {
        try {
            login(new LoginInput(username, currentPassword));
        } catch (ResponseStatusException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Le mot de passe actuel est incorrect.");
        }
        changePassword(userId, newPassword);
    }

    @Override
    public void changePassword(String userId, String newPassword) {
        try {
            CredentialRepresentation creds = new CredentialRepresentation();
            creds.setType(CredentialRepresentation.PASSWORD);
            creds.setValue(newPassword);
            creds.setTemporary(false);
            keycloak.realm(realm).users().get(userId).resetPassword(creds);
            log.info("Mot de passe modifié avec succès dans Keycloak pour l'utilisateur ID: {}", userId);
        } catch (Exception e) {
            log.error("Exception lors de la modification du mot de passe dans Keycloak pour l'utilisateur ID: {}", userId, e);
            //TODO: mettre en place un mécanisme pour identifier les erreurs de modification de mot de passe dans Keycloak et les remonter correctement pour les administrateurs (dans clickhouse par exemple)
            throw new RuntimeException(GlobalConstants.ERROR_KEYCLOAK_CHANGE_PASSWORD, e);
        }
    }


    @Override
    public boolean motDePasseADefinir(String iamId) {
        try {
            List<String> actions = keycloak.realm(realm).users().get(iamId)
                    .toRepresentation().getRequiredActions();
            return actions != null && actions.contains(ACTION_MOT_DE_PASSE);
        } catch (RuntimeException e) {
            log.error("Lecture du compte Keycloak {} impossible", iamId, e);
            throw new AuthentificationIndisponibleException();
        }
    }

    @Override
    public void remettreMotDePasseProvisoire(String iamId, String motDePasse) {
        try {
            CredentialRepresentation creds = new CredentialRepresentation();
            creds.setType(CredentialRepresentation.PASSWORD);
            creds.setValue(motDePasse);
            creds.setTemporary(true);
            keycloak.realm(realm).users().get(iamId).resetPassword(creds);
            log.info("Mot de passe provisoire remis pour le compte Keycloak {}", iamId);
        } catch (RuntimeException e) {
            log.error("Remise du mot de passe provisoire du compte Keycloak {} impossible", iamId, e);
            throw new AuthentificationIndisponibleException();
        }
    }

    @Override
    public void setUserActive(String username, boolean active) {
        try {
            List<UserRepresentation> users = keycloak.realm(realm).users().search(username, true);
            if (users != null && !users.isEmpty()) {
                UserRepresentation user = users.get(0);
                user.setEnabled(active);
                keycloak.realm(realm).users().get(user.getId()).update(user);
                log.info("Statut du compte Keycloak mis à jour pour '{}': enabled={}", username, active);
            } else {
                log.warn("Utilisateur Keycloak '{}' introuvable lors de la mise à jour du statut", username);
            }
        } catch (Exception e) {
            log.warn("Impossible de mettre à jour le statut Keycloak pour '{}': {}", username, e.getMessage());
        }
    }

    @Override
    public void changerEmail(String username, String email) {
        List<UserRepresentation> users;
        try {
            users = keycloak.realm(realm).users().search(username, true);
        } catch (Exception e) {
            throw new IllegalStateException("Keycloak injoignable : " + e.getMessage(), e);
        }
        if (users == null || users.isEmpty()) {
            throw new IllegalStateException("Utilisateur Keycloak '" + username + "' introuvable.");
        }
        UserRepresentation user = users.get(0);
        user.setEmail(email);
        user.setEmailVerified(true);
        try {
            keycloak.realm(realm).users().get(user.getId()).update(user);
        } catch (Exception e) {
            throw new IllegalStateException("Keycloak refuse l'adresse " + email + " : " + e.getMessage(), e);
        }
        log.info("Adresse e-mail Keycloak de '{}' remplacée par l'adresse professionnelle", username);
    }

    @Override
    public void deleteKeycloakUser(String username) {
        try {
            List<UserRepresentation> users = keycloak.realm(realm).users().search(username, true);
            if (users != null && !users.isEmpty()) {
                for (UserRepresentation user : users) {
                    keycloak.realm(realm).users().delete(user.getId());
                    log.info("Utilisateur Keycloak '{}' (ID: {}) supprimé avec succès.", username, user.getId());
                }
            } else {
                log.info("Utilisateur Keycloak '{}' non trouvé pour suppression.", username);
            }
        } catch (Exception e) {
            log.warn("Impossible de supprimer l'utilisateur Keycloak '{}' : {}", username, e.getMessage());
        }
    }

    @Override
    public void purgeAllKeycloakUsers() {
        try {
            List<UserRepresentation> users = keycloak.realm(realm).users().list(0, 1000);
            if (users != null && !users.isEmpty()) {
                log.info("Purge de {} utilisateurs dans Keycloak (realm: {})...", users.size(), realm);
                for (UserRepresentation user : users) {
                    try {
                        keycloak.realm(realm).users().delete(user.getId());
                        log.info("Utilisateur Keycloak purgé: {}", user.getUsername());
                    } catch (Exception ex) {
                        log.warn("Impossible de supprimer l'utilisateur Keycloak {}: {}", user.getUsername(), ex.getMessage());
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Erreur lors de la purge générale des utilisateurs Keycloak : {}", e.getMessage());
        }
    }
}
