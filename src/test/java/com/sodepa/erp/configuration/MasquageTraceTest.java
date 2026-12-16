package com.sodepa.erp.configuration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Les corps tracés dans ClickHouse ne gardent aucun mot de passe ni jeton
 * (#219 : les champs du premier mot de passe et de sa remise).
 */
class MasquageTraceTest {

    @Test
    @DisplayName("toute clé qui contient password ou motDePasse est masquée")
    void clesDeMotDePasse() {
        String corps = "{\"username\":\"j.dupont\",\"motDePasseProvisoire\":\"Prov#1aB\","
                + "\"nouveauMotDePasse\":\"Nouv#2cD\",\"password\":\"P#3eF\",\"currentPassword\":\"C#4gH\"}";
        String masque = TrackingUserActionsFilter.maskSensitiveData(corps);
        assertEquals("{\"username\":\"j.dupont\",\"motDePasseProvisoire\":\"***\","
                + "\"nouveauMotDePasse\":\"***\",\"password\":\"***\",\"currentPassword\":\"***\"}", masque);
    }

    @Test
    @DisplayName("un guillemet échappé dans le mot de passe ne laisse rien fuir")
    void guillemetEchappe() {
        String corps = "{\"nouveauMotDePasse\":\"Deb\\\"FinSecrete#9\",\"username\":\"j.dupont\"}";
        String masque = TrackingUserActionsFilter.maskSensitiveData(corps);
        assertFalse(masque.contains("FinSecrete"), masque);
        assertTrue(masque.contains("\"username\":\"j.dupont\""), masque);
    }

    @Test
    @DisplayName("les jetons rendus par la connexion sont masqués")
    void jetons() {
        String corps = "{\"access_token\":\"eyJ.a.b\",\"refresh_token\":\"eyJ.c.d\",\"id_token\":\"eyJ.e.f\",\"expires_in\":300}";
        assertEquals("{\"access_token\":\"***\",\"refresh_token\":\"***\",\"id_token\":\"***\",\"expires_in\":300}",
                TrackingUserActionsFilter.maskSensitiveData(corps));
    }

    @Test
    @DisplayName("les autres champs restent lisibles")
    void autresChamps() {
        String corps = "{\"username\":\"j.dupont\",\"motif\":\"oubli\"}";
        assertEquals(corps, TrackingUserActionsFilter.maskSensitiveData(corps));
        assertNull(TrackingUserActionsFilter.maskSensitiveData(null));
    }

    @Test
    @DisplayName("une valeur très longue est masquée sans épuiser la pile : la trace n'est pas perdue")
    void valeurTresLongue() {
        for (int n : new int[]{1_000, 5_000, 100_000}) {
            assertEquals("{\"password\":\"***\"}",
                    TrackingUserActionsFilter.maskSensitiveData("{\"password\":\"" + "a".repeat(n) + "\"}"));
            assertEquals("{\"password\":\"***\"}",
                    TrackingUserActionsFilter.maskSensitiveData("{\"password\":\"" + "\\\"".repeat(n) + "\"}"));
        }
    }

    @Test
    @DisplayName("les jetons en camelCase, comme les reçoit /api/auth/refresh, sont masqués")
    void jetonsCamelCase() {
        assertEquals("{\"refreshToken\":\"***\",\"accessToken\":\"***\"}",
                TrackingUserActionsFilter.maskSensitiveData("{\"refreshToken\":\"eyJ.a\",\"accessToken\":\"eyJ.b\"}"));
    }

    @Test
    @DisplayName("un corps tronqué au milieu d'un secret ne le laisse pas lire")
    void corpsTronque() {
        assertEquals("{\"password\":\"***", TrackingUserActionsFilter.maskSensitiveData("{\"password\":\"Secret#1"));
        assertEquals("{\"password\":\"***\\", TrackingUserActionsFilter.maskSensitiveData("{\"password\":\"Secret#1\\"));
    }

    @Test
    @DisplayName("aucun contenu tracé sur les routes d'authentification, et un jeton d'adresse est masqué")
    void authentificationEtAdresse() {
        assertTrue(TrackingUserActionsFilter.contenuATaire("/api/auth/login"));
        assertFalse(TrackingUserActionsFilter.contenuATaire("/api/authors"));
        assertTrue(TrackingUserActionsFilter.contenuATaire("/api/v1/messagerie/moi/messages/12"));
        assertTrue(TrackingUserActionsFilter.contenuATaire("/api/v1/messagerie/moi"));
        assertFalse(TrackingUserActionsFilter.contenuATaire("/api/v1/messagerie/boites"));
        assertFalse(TrackingUserActionsFilter.contenuATaire("/api/v1/messagerie/moisson"));
        assertTrue(TrackingUserActionsFilter.contenuATaire("/api/v1/discussions/12/messages"));
        assertTrue(TrackingUserActionsFilter.contenuATaire("/api/v1/visio/invitation/entree"));
        assertTrue(TrackingUserActionsFilter.contenuATaire("/api/v1/discussions/consultations/12/messages"));
        assertEquals("a=1&access_token=***&b=2", TrackingUserActionsFilter.masquerParametres("a=1&access_token=eyJ.x&b=2"));
    }

    @Test
    @DisplayName("un contenu qu'on ne sait pas masquer est remplacé par une mention, pas perdu")
    void contenuIllisible() {
        assertEquals("[contenu non tracé]", TrackingUserActionsFilter.contenuOuMention(() -> {
            throw new StackOverflowError();
        }));
    }
}
