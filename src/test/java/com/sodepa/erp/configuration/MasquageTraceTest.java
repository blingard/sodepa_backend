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
}
