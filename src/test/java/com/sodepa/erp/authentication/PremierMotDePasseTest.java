package com.sodepa.erp.authentication;

import com.sodepa.erp.authentication.application.inputs.LoginInput;
import com.sodepa.erp.authentication.application.inputs.RefreshInput;
import com.sodepa.erp.authentication.infrastructure.adapter.AuthenticationAdapter;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.share.erreurs.AuthentificationIndisponibleException;
import com.sodepa.erp.share.erreurs.IdentifiantsRefusesException;
import com.sodepa.erp.share.erreurs.MotDePasseADefinirException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.admin.client.resource.UserResource;
import org.keycloak.admin.client.resource.UsersResource;
import org.keycloak.representations.idm.CredentialRepresentation;
import org.keycloak.representations.idm.UserRepresentation;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * #219 : la connexion d'un compte au mot de passe provisoire répond 403
 * {@code MOT_DE_PASSE_A_DEFINIR}, et {@code /api/auth/premier-mot-de-passe}
 * remplace ce mot de passe puis ouvre la session.
 */
class PremierMotDePasseTest {

    private static final String PROVISOIRE = "Provisoire#2026x";
    private static final String NOUVEAU = "MonChoix#2027y";
    private static final String NON_FINALISE =
            "{\"error\":\"invalid_grant\",\"error_description\":\"Account is not fully set up\"}";
    private static final String MAUVAIS_MOT_DE_PASSE =
            "{\"error\":\"invalid_grant\",\"error_description\":\"Invalid user credentials\"}";
    private static final Map<String, Object> JETONS = Map.of("access_token", "a", "refresh_token", "r");

    private final Keycloak keycloak = mock(Keycloak.class);
    private final RestTemplate http = mock(RestTemplate.class);
    private final UsersResource comptes = mock(UsersResource.class);
    private final UserResource compte = mock(UserResource.class);
    private final String iamId = UUID.randomUUID().toString();

    private AuthenticationAdapter adaptateur;

    @BeforeEach
    void preparer() {
        RealmResource royaume = mock(RealmResource.class);
        when(keycloak.realm("sodepa")).thenReturn(royaume);
        when(royaume.users()).thenReturn(comptes);
        UserRepresentation trouve = new UserRepresentation();
        trouve.setId(iamId);
        when(comptes.search("j.dupont", true)).thenReturn(List.of(trouve));
        when(comptes.get(iamId)).thenReturn(compte);

        adaptateur = new AuthenticationAdapter(keycloak, http);
        ReflectionTestUtils.setField(adaptateur, "serverUrl", "http://kc");
        ReflectionTestUtils.setField(adaptateur, "realm", "sodepa");
        ReflectionTestUtils.setField(adaptateur, "clientId", "erp");
        ReflectionTestUtils.setField(adaptateur, "clientSecret", "secret");
    }

    /** Keycloak répond au grant selon le mot de passe présenté. */
    private void keycloakRepond(String motDePasse, Object reponse) {
        var appel = when(http.postForEntity(anyString(), argThat(grantAvec(motDePasse)), eq(Map.class)));
        if (reponse instanceof RuntimeException e) {
            appel.thenThrow(e);
        } else {
            appel.thenReturn(ResponseEntity.ok((Map) reponse));
        }
    }

    @SuppressWarnings("unchecked")
    private static org.mockito.ArgumentMatcher<HttpEntity<?>> grantAvec(String motDePasse) {
        return entite -> entite != null && entite.getBody() instanceof MultiValueMap<?, ?> corps
                && motDePasse.equals(((MultiValueMap<String, String>) corps).getFirst("password"));
    }

    private static HttpClientErrorException refus(HttpStatus statut, String corps) {
        return HttpClientErrorException.create(statut, statut.getReasonPhrase(), HttpHeaders.EMPTY,
                corps.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8);
    }

    private static String code(ApiException e) {
        return e.getCode();
    }

    @Nested
    @DisplayName("connexion")
    class Connexion {

        @Test
        @DisplayName("mot de passe provisoire juste : 403 MOT_DE_PASSE_A_DEFINIR")
        void provisoire() {
            keycloakRepond(PROVISOIRE, refus(HttpStatus.BAD_REQUEST, NON_FINALISE));
            MotDePasseADefinirException e = assertThrows(MotDePasseADefinirException.class,
                    () -> adaptateur.login(new LoginInput("j.dupont", PROVISOIRE)));
            assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
            assertEquals("MOT_DE_PASSE_A_DEFINIR", code(e));
        }

        @Test
        @DisplayName("mauvais mot de passe : 401, que le compte soit activé ou non")
        void mauvaisMotDePasse() {
            keycloakRepond("faux", refus(HttpStatus.UNAUTHORIZED, MAUVAIS_MOT_DE_PASSE));
            assertThrows(IdentifiantsRefusesException.class, () -> adaptateur.login(new LoginInput("j.dupont", "faux")));
        }

        @Test
        @DisplayName("le rafraîchissement ne signale jamais un mot de passe à définir")
        void rafraichissement() {
            when(http.postForEntity(anyString(), any(), eq(Map.class)))
                    .thenThrow(refus(HttpStatus.BAD_REQUEST, NON_FINALISE));
            assertThrows(IdentifiantsRefusesException.class, () -> adaptateur.refreshToken(new RefreshInput("r")));
        }
    }

    @Nested
    @DisplayName("premier mot de passe")
    class Premier {

        @Test
        @DisplayName("provisoire juste : le nouveau est posé définitif, l'action retirée, la session ouverte")
        void succes() {
            keycloakRepond(PROVISOIRE, refus(HttpStatus.BAD_REQUEST, NON_FINALISE));
            keycloakRepond(NOUVEAU, JETONS);
            UserRepresentation fiche = new UserRepresentation();
            fiche.setRequiredActions(new ArrayList<>(List.of("UPDATE_PASSWORD", "VERIFY_EMAIL")));
            when(compte.toRepresentation()).thenReturn(fiche);

            assertEquals(JETONS, adaptateur.premierMotDePasse("j.dupont", PROVISOIRE, NOUVEAU));

            ArgumentCaptor<CredentialRepresentation> pose = ArgumentCaptor.forClass(CredentialRepresentation.class);
            verify(compte).resetPassword(pose.capture());
            assertEquals(NOUVEAU, pose.getValue().getValue());
            assertFalse(pose.getValue().isTemporary());
            ArgumentCaptor<UserRepresentation> misAJour = ArgumentCaptor.forClass(UserRepresentation.class);
            verify(compte).update(misAJour.capture());
            assertEquals(List.of("VERIFY_EMAIL"), misAJour.getValue().getRequiredActions());
        }

        @Test
        @DisplayName("action déjà retirée par Keycloak : pas de mise à jour superflue")
        void actionDejaRetiree() {
            keycloakRepond(PROVISOIRE, refus(HttpStatus.BAD_REQUEST, NON_FINALISE));
            keycloakRepond(NOUVEAU, JETONS);
            when(compte.toRepresentation()).thenReturn(new UserRepresentation());

            assertEquals(JETONS, adaptateur.premierMotDePasse("j.dupont", PROVISOIRE, NOUVEAU));
            verify(compte, never()).update(any());
        }

        @Test
        @DisplayName("provisoire erroné : 401, rien n'est changé")
        void provisoireErrone() {
            keycloakRepond("faux", refus(HttpStatus.UNAUTHORIZED, MAUVAIS_MOT_DE_PASSE));
            assertThrows(IdentifiantsRefusesException.class,
                    () -> adaptateur.premierMotDePasse("j.dupont", "faux", NOUVEAU));
            verifyNoInteractions(compte);
        }

        @Test
        @DisplayName("compte déjà activé : 401 comme un mauvais mot de passe, la session de vérification est fermée")
        void compteDejaActive() {
            keycloakRepond(PROVISOIRE, JETONS);
            assertThrows(IdentifiantsRefusesException.class,
                    () -> adaptateur.premierMotDePasse("j.dupont", PROVISOIRE, NOUVEAU));
            verifyNoInteractions(compte);
            verify(http).postForEntity(endsWith("/logout"), any(), eq(String.class));
        }

        @Test
        @DisplayName("nouveau identique au provisoire : 400 MOT_DE_PASSE_INCHANGE, sans appel à Keycloak")
        void inchange() {
            RequeteInvalideException e = assertThrows(RequeteInvalideException.class,
                    () -> adaptateur.premierMotDePasse("j.dupont", PROVISOIRE, PROVISOIRE));
            assertEquals("MOT_DE_PASSE_INCHANGE", code(e));
            verifyNoInteractions(http, keycloak);
        }

        @Test
        @DisplayName("Keycloak injoignable : 503")
        void keycloakInjoignable() {
            when(http.postForEntity(anyString(), any(), eq(Map.class)))
                    .thenThrow(new ResourceAccessException("délai dépassé"));
            assertThrows(AuthentificationIndisponibleException.class,
                    () -> adaptateur.premierMotDePasse("j.dupont", PROVISOIRE, NOUVEAU));
        }

        @Test
        @DisplayName("administration Keycloak en échec pendant le changement : 503, pas de 500")
        void echecAdministration() {
            keycloakRepond(PROVISOIRE, refus(HttpStatus.BAD_REQUEST, NON_FINALISE));
            doThrow(new jakarta.ws.rs.ProcessingException("refusé")).when(compte).resetPassword(any());
            assertThrows(AuthentificationIndisponibleException.class,
                    () -> adaptateur.premierMotDePasse("j.dupont", PROVISOIRE, NOUVEAU));
        }
    }

    @Nested
    @DisplayName("remise d'un mot de passe provisoire")
    class Remise {

        @Test
        @DisplayName("un compte qui doit encore définir son mot de passe est signalé")
        void aDefinir() {
            UserRepresentation fiche = new UserRepresentation();
            fiche.setRequiredActions(List.of("UPDATE_PASSWORD"));
            when(compte.toRepresentation()).thenReturn(fiche);
            assertTrue(adaptateur.motDePasseADefinir(iamId));

            when(compte.toRepresentation()).thenReturn(new UserRepresentation());
            assertFalse(adaptateur.motDePasseADefinir(iamId));
        }

        @Test
        @DisplayName("le mot de passe remis reste provisoire")
        void resteProvisoire() {
            adaptateur.remettreMotDePasseProvisoire(iamId, PROVISOIRE);
            ArgumentCaptor<CredentialRepresentation> pose = ArgumentCaptor.forClass(CredentialRepresentation.class);
            verify(compte).resetPassword(pose.capture());
            assertEquals(PROVISOIRE, pose.getValue().getValue());
            assertTrue(pose.getValue().isTemporary());
        }
    }
}
