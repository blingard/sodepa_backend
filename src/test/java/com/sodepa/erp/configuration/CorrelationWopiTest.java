package com.sodepa.erp.configuration;

import com.sodepa.erp.share.GlobalConstants;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;

class CorrelationWopiTest {

    private final TrackingUserActionsFilter filtre =
            new TrackingUserActionsFilter(null, null, null, null, null, null);

    @Test
    @DisplayName("le serveur d'édition appelle l'hôte WOPI sans en-tête de corrélation : on lui en attribue un")
    void wopiSansEnTete() throws Exception {
        MockHttpServletRequest requete = new MockHttpServletRequest("GET", "/wopi/files/abc");
        requete.setServletPath("/wopi/files/abc");
        MockHttpServletResponse reponse = new MockHttpServletResponse();

        assertTrue(filtre.preHandle(requete, reponse, null));
        assertTrue(reponse.getHeader(GlobalConstants.CORRELATION_ID_HEADER).startsWith("WOPI-"));
    }

    @Test
    @DisplayName("le serveur vidéo annonce sans en-tête de corrélation, et sa signature n'est pas prise pour une session")
    void annonceVisioSansEnTete() throws Exception {
        MockHttpServletRequest requete = new MockHttpServletRequest("POST", "/api/v1/visio/annonces");
        requete.setServletPath("/api/v1/visio/annonces");
        requete.addHeader("Authorization", "signature-du-serveur-video");
        MockHttpServletResponse reponse = new MockHttpServletResponse();

        assertTrue(filtre.preHandle(requete, reponse, null));
        assertTrue(reponse.getHeader(GlobalConstants.CORRELATION_ID_HEADER).startsWith("VISIO-"));

        MockFilterChain suite = new MockFilterChain();
        new JwtAuthenticationFilter(null).doFilter(requete, reponse, suite);
        assertNotNull(suite.getRequest());
    }

    @Test
    @DisplayName("le lecteur vidéo du navigateur passe sans en-tête de corrélation")
    void lectureVideoSansEnTete() throws Exception {
        MockHttpServletRequest requete =
                new MockHttpServletRequest("GET", "/api/v1/visio/enregistrements/telecharger");
        requete.setServletPath("/api/v1/visio/enregistrements/telecharger");
        MockHttpServletResponse reponse = new MockHttpServletResponse();

        MockFilterChain suite = new MockFilterChain();
        new JwtAuthenticationFilter(null).doFilter(requete, reponse, suite);
        assertNotNull(suite.getRequest());
        assertTrue(filtre.preHandle(requete, reponse, null));
    }

    @Test
    @DisplayName("ailleurs, l'en-tête de corrélation reste exigé")
    void apiSansEnTete() {
        MockHttpServletRequest requete = new MockHttpServletRequest("GET", "/api/ged/v2/documents");
        requete.setServletPath("/api/ged/v2/documents");

        assertThrows(RequeteInvalideException.class,
                () -> filtre.preHandle(requete, new MockHttpServletResponse(), null));
        assertFalse(TrackingUserActionsFilter.appelWopi("/api/wopi/files/abc"));
    }
}
