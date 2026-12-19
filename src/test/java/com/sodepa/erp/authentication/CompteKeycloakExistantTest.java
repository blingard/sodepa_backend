package com.sodepa.erp.authentication;

import com.sodepa.erp.authentication.infrastructure.adapter.AuthenticationAdapter;
import com.sodepa.erp.share.GlobalConstants;
import com.sodepa.erp.authentication.application.ports.MotDePasseInitial;
import jakarta.ws.rs.core.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.admin.client.resource.UserResource;
import org.keycloak.admin.client.resource.UsersResource;
import org.keycloak.representations.idm.UserRepresentation;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Un rechargement des données recrée les comptes en base avec de nouveaux
 * identifiants alors qu'ils existent déjà dans Keycloak (409). Le compte
 * Keycloak doit alors porter le nouvel identifiant local, sinon les jetons
 * désignent un utilisateur introuvable et toutes les requêtes répondent 401.
 */
class CompteKeycloakExistantTest {

    private final UUID iamId = UUID.randomUUID();
    private UsersResource users;
    private UserResource compte;
    private UserRepresentation representation;
    private AuthenticationAdapter adaptateur;

    @BeforeEach
    void preparer() {
        Keycloak keycloak = mock(Keycloak.class);
        RealmResource realmResource = mock(RealmResource.class);
        users = mock(UsersResource.class);
        compte = mock(UserResource.class);
        Response conflit = mock(Response.class);
        when(keycloak.realm("sodepa")).thenReturn(realmResource);
        when(realmResource.users()).thenReturn(users);
        when(users.create(any(UserRepresentation.class))).thenReturn(conflit);
        when(conflit.getStatus()).thenReturn(409);
        UserRepresentation trouve = new UserRepresentation();
        trouve.setId(iamId.toString());
        trouve.setUsername("desire.wetjeng");
        when(users.search("desire.wetjeng", true)).thenReturn(List.of(trouve));
        when(users.get(iamId.toString())).thenReturn(compte);
        representation = new UserRepresentation();
        representation.setId(iamId.toString());
        when(compte.toRepresentation()).thenReturn(representation);

        adaptateur = new AuthenticationAdapter(keycloak, mock(RestTemplate.class));
        ReflectionTestUtils.setField(adaptateur, "realm", "sodepa");
    }

    @Test
    @DisplayName("Compte déjà présent dans Keycloak : son USER_ID est réaligné sur l'identifiant local")
    void realigneUserIdSurConflit() {
        representation.setAttributes(Map.of(GlobalConstants.USER_ID, List.of(UUID.randomUUID().toString()),
                "autre", List.of("conservé")));
        UUID idLocal = UUID.randomUUID();

        UUID resultat = creer(idLocal);

        assertEquals(iamId, resultat);
        ArgumentCaptor<UserRepresentation> captor = ArgumentCaptor.forClass(UserRepresentation.class);
        verify(compte).update(captor.capture());
        assertEquals(List.of(idLocal.toString()), captor.getValue().getAttributes().get(GlobalConstants.USER_ID));
        assertEquals(List.of("conservé"), captor.getValue().getAttributes().get("autre"));
    }

    @Test
    @DisplayName("Compte déjà présent et déjà aligné : aucune écriture dans Keycloak")
    void aucuneEcritureSiDejaAligne() {
        UUID idLocal = UUID.randomUUID();
        representation.setAttributes(Map.of(GlobalConstants.USER_ID, List.of(idLocal.toString())));

        assertEquals(iamId, creer(idLocal));
        verify(compte, never()).update(any());
    }

    @Test
    @DisplayName("Compte déjà présent sans attribut : USER_ID est posé")
    void poseUserIdSansAttribut() {
        UUID idLocal = UUID.randomUUID();

        creer(idLocal);

        ArgumentCaptor<UserRepresentation> captor = ArgumentCaptor.forClass(UserRepresentation.class);
        verify(compte).update(captor.capture());
        assertEquals(List.of(idLocal.toString()), captor.getValue().getAttributes().get(GlobalConstants.USER_ID));
    }

    private UUID creer(UUID idLocal) {
        return adaptateur.createKeycloakUser(idLocal, "desire.wetjeng", "desire.wetjeng@sodepa.cm",
                "Désiré", "WETJENG", true, MotDePasseInitial.definitif("Mot#De#Passe#Semis9"));
    }
}
