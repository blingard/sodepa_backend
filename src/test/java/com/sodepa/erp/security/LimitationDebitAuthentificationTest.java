package com.sodepa.erp.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.configuration.ratelimit.EndpointRateLimitInterceptor;
import com.sodepa.erp.configuration.ratelimit.EndpointThrottleProperties;
import com.sodepa.erp.configuration.ratelimit.EndpointThrottleService;
import com.sodepa.erp.configuration.ratelimit.IdentifiantConnexionFilter;
import com.sodepa.erp.configuration.ratelimit.ThrottleKeyType;
import com.sodepa.erp.configuration.ratelimit.ThrottleResponseWriter;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Limitation de débit de l'authentification (#225) : un compteur par compte et
 * par adresse pour la saisie d'un mot de passe, un plafond par adresse, des
 * compteurs à part pour le renouvellement des jetons et la déconnexion.
 */
class LimitationDebitAuthentificationTest {

    private static final String LOGIN = "/api/auth/login";
    private static final String SITE = "10.20.0.1";

    /** Doublure du service : compteurs en mémoire, par règle et par clé. */
    static final class CompteursFake extends EndpointThrottleService {
        final Map<String, Integer> compteurs = new HashMap<>();
        final List<String> cles = new ArrayList<>();

        CompteursFake() {
            super(null);
        }

        @Override
        public boolean isAllowed(EndpointThrottleProperties.Rule rule, String key) {
            String cle = rule.getName() + "::" + key;
            cles.add(cle);
            return compteurs.merge(cle, 1, Integer::sum) <= rule.getLimit();
        }
    }

    private EndpointThrottleProperties proprietes;
    private CompteursFake compteurs;
    private EndpointRateLimitInterceptor intercepteur;
    private IdentifiantConnexionFilter filtre;

    @BeforeEach
    void preparer() {
        proprietes = reglesDeLApplication();
        compteurs = new CompteursFake();
        intercepteur = new EndpointRateLimitInterceptor(proprietes, compteurs, new ThrottleResponseWriter(new ObjectMapper()));
        filtre = new IdentifiantConnexionFilter(proprietes);
    }

    /** Les règles telles que l'application les lit dans {@code application.yml}. */
    static EndpointThrottleProperties reglesDeLApplication() {
        return Binder.get(environnement())
                .bind("app.interceptor-throttle", EndpointThrottleProperties.class)
                .orElseThrow(() -> new AssertionError("app.interceptor-throttle absent de application.yml"));
    }

    private static StandardEnvironment environnement() {
        try {
            StandardEnvironment env = new StandardEnvironment();
            for (PropertySource<?> source : new YamlPropertySourceLoader()
                    .load("application.yml", new ClassPathResource("application.yml"))) {
                env.getPropertySources().addLast(source);
            }
            ConfigurationPropertySources.attach(env);
            return env;
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }

    private static MockHttpServletRequest post(String chemin, String adresse, String corps) {
        MockHttpServletRequest requete = new MockHttpServletRequest("POST", chemin);
        requete.setServletPath(chemin);
        requete.setRemoteAddr(adresse);
        requete.setContentType("application/json");
        requete.setContent(corps.getBytes(StandardCharsets.UTF_8));
        return requete;
    }

    /** Passe la requête par le filtre puis par l'intercepteur ; vrai si elle est admise. */
    private boolean appeler(MockHttpServletRequest requete) throws Exception {
        MockFilterChain chaine = new MockFilterChain();
        filtre.doFilter(requete, new MockHttpServletResponse(), chaine);
        HttpServletRequest transmise = (HttpServletRequest) Objects.requireNonNull(chaine.getRequest());
        return intercepteur.preHandle(transmise, new MockHttpServletResponse(), new Object());
    }

    private boolean connexion(String adresse, String identifiant) throws Exception {
        return appeler(post(LOGIN, adresse, "{\"username\":\"" + identifiant + "\",\"password\":\"x\"}"));
    }

    @Test
    @DisplayName("appel de trop : 429 avec le code et le message en français que lit le front")
    void formeDuRefus() throws Exception {
        MockHttpServletResponse refus = new MockHttpServletResponse();
        for (int appels = 0; intercepteur.preHandle(post(LOGIN, "10.0.0.9", "{}"), refus, new Object()); appels++) {
            assertTrue(appels < 1000, "jamais limité");
        }

        Map<?, ?> corps = new ObjectMapper().readValue(refus.getContentAsByteArray(), Map.class);
        assertEquals(429, refus.getStatus());
        assertEquals("RATE_LIMIT_EXCEEDED", corps.get("code"));
        assertEquals("Trop de demandes en peu de temps. Patientez une minute, puis réessayez.", corps.get("message"));
        assertEquals(Set.of("timestamp", "status", "code", "message", "path"), corps.keySet());
    }

    @Nested
    @DisplayName("règles de application.yml")
    class Regles {

        private EndpointThrottleProperties.Rule regleDe(String chemin) {
            return proprietes.getRules().stream()
                    .filter(r -> r.getPathPatterns().contains(chemin))
                    .findFirst().orElseThrow(() -> new AssertionError("aucune règle pour " + chemin));
        }

        @Test
        @DisplayName("connexion et premier mot de passe : par adresse et identifiant, plafond par adresse")
        void saisieDuMotDePasse() {
            EndpointThrottleProperties.Rule login = regleDe(LOGIN);
            assertEquals(ThrottleKeyType.PUBLIC_IP_AND_USERNAME, login.getKeyType());
            assertEquals(login, regleDe("/api/auth/premier-mot-de-passe"));
            assertTrue(login.getIpLimit() > login.getLimit(), "le plafond d'un site dépasse celui d'un compte");
        }

        @Test
        @DisplayName("renouvellement et déconnexion : chacun son compteur, plus large")
        void compteursSepares() {
            EndpointThrottleProperties.Rule login = regleDe(LOGIN);
            EndpointThrottleProperties.Rule refresh = regleDe("/api/auth/refresh");
            EndpointThrottleProperties.Rule logout = regleDe("/api/auth/logout");
            assertFalse(refresh.getName().equals(login.getName()) || logout.getName().equals(login.getName())
                    || refresh.getName().equals(logout.getName()));
            assertTrue(refresh.getLimit() > login.getIpLimit());
            assertTrue(logout.getLimit() >= refresh.getLimit());
        }

        @Test
        @DisplayName("aucun proxy de confiance par défaut : l'adresse TCP fait foi")
        void aucunProxyParDefaut() {
            assertEquals("", environnement().getProperty("server.tomcat.remoteip.internal-proxies"));
        }
    }

    @Nested
    @DisplayName("filtre de l'identifiant")
    class Filtre {

        @Test
        @DisplayName("lit l'identifiant en minuscules et rend un corps identique au contrôleur")
        void corpsRelu() throws Exception {
            String corps = "{\"username\":\" M.Ewane \",\"password\":\"secret\"}";
            MockHttpServletRequest requete = post(LOGIN, SITE, corps);
            MockFilterChain chaine = new MockFilterChain();

            filtre.doFilter(requete, new MockHttpServletResponse(), chaine);

            HttpServletRequest transmise = (HttpServletRequest) Objects.requireNonNull(chaine.getRequest());
            assertEquals("m.ewane", transmise.getAttribute(IdentifiantConnexionFilter.ATTRIBUT_IDENTIFIANT));
            assertArrayEquals(corps.getBytes(StandardCharsets.UTF_8), transmise.getInputStream().readAllBytes());
        }

        @Test
        @DisplayName("corps trop long : rendu en entier, sans identifiant retenu")
        void corpsTropLong() throws Exception {
            String corps = "{\"username\":\"m.ewane\",\"bourrage\":\"" + "x".repeat(20_000) + "\"}";
            MockHttpServletRequest requete = post(LOGIN, SITE, corps);
            MockFilterChain chaine = new MockFilterChain();

            filtre.doFilter(requete, new MockHttpServletResponse(), chaine);

            HttpServletRequest transmise = (HttpServletRequest) Objects.requireNonNull(chaine.getRequest());
            assertNull(transmise.getAttribute(IdentifiantConnexionFilter.ATTRIBUT_IDENTIFIANT));
            assertArrayEquals(corps.getBytes(StandardCharsets.UTF_8), transmise.getInputStream().readAllBytes());
        }

        @Test
        @DisplayName("corps illisible : transmis tel quel, la validation répondra")
        void corpsIllisible() throws Exception {
            MockHttpServletRequest requete = post(LOGIN, SITE, "pas du json");
            MockFilterChain chaine = new MockFilterChain();

            filtre.doFilter(requete, new MockHttpServletResponse(), chaine);

            HttpServletRequest transmise = (HttpServletRequest) Objects.requireNonNull(chaine.getRequest());
            assertNull(transmise.getAttribute(IdentifiantConnexionFilter.ATTRIBUT_IDENTIFIANT));
            assertEquals("pas du json", new String(transmise.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
        }

        @Test
        @DisplayName("ne touche pas aux autres routes")
        void autresRoutes() throws Exception {
            MockHttpServletRequest requete = post("/api/auth/refresh", SITE, "{\"refreshToken\":\"r\"}");
            MockFilterChain chaine = new MockFilterChain();

            filtre.doFilter(requete, new MockHttpServletResponse(), chaine);

            assertEquals(requete, chaine.getRequest());
        }
    }

    @Nested
    @DisplayName("compteurs")
    class Compteurs {

        @Test
        @DisplayName("les agents d'un même site ont chacun leur compteur")
        void agentsDUnMemeSite() throws Exception {
            int plafond = proprietes.getRules().stream()
                    .filter(r -> r.getPathPatterns().contains(LOGIN)).findFirst().orElseThrow().getLimit();
            for (int i = 0; i < plafond; i++) {
                assertTrue(connexion(SITE, "m.ewane"));
            }

            assertFalse(connexion(SITE, "m.ewane"), "le compte a épuisé ses essais depuis cette adresse");
            assertTrue(connexion(SITE, "a.nkolo"), "un collègue du même site se connecte toujours");
            assertTrue(connexion("10.30.0.1", "m.ewane"), "même compte, autre site : autre compteur");
        }

        @Test
        @DisplayName("l'identifiant ne dépend pas de la casse saisie")
        void casse() throws Exception {
            connexion(SITE, "M.Ewane");
            connexion(SITE, "m.ewane");

            assertEquals(2, compteurs.compteurs.get("sodepa-auth-identifiants::" + SITE + "_m.ewane"));
        }

        @Test
        @DisplayName("au-delà du plafond de l'adresse, même un nouvel identifiant est refusé")
        void plafondDeLAdresse() throws Exception {
            EndpointThrottleProperties.Rule login = proprietes.getRules().stream()
                    .filter(r -> r.getPathPatterns().contains(LOGIN)).findFirst().orElseThrow();
            for (int i = 0; i < login.getIpLimit(); i++) {
                assertTrue(connexion(SITE, "essai" + i));
            }

            MockHttpServletRequest requete = post(LOGIN, SITE, "{\"username\":\"nouveau\",\"password\":\"x\"}");
            MockFilterChain chaine = new MockFilterChain();
            filtre.doFilter(requete, new MockHttpServletResponse(), chaine);
            MockHttpServletResponse reponse = new MockHttpServletResponse();
            assertFalse(intercepteur.preHandle((HttpServletRequest) chaine.getRequest(), reponse, new Object()));
            assertEquals(429, reponse.getStatus());
        }

        @Test
        @DisplayName("le renouvellement des jetons ne consomme pas les essais de connexion")
        void renouvellementSepare() throws Exception {
            assertTrue(appeler(post("/api/auth/refresh", SITE, "{\"refreshToken\":\"r\"}")));

            assertNotNull(compteurs.compteurs.get("sodepa-auth-refresh::" + SITE));
            assertTrue(compteurs.cles.stream().noneMatch(c -> c.startsWith("sodepa-auth-identifiants")));
        }

        @Test
        @DisplayName("un en-tête X-Forwarded-For forgé ne change pas le compteur")
        void enTeteForge() throws Exception {
            for (int i = 0; i < 3; i++) {
                MockHttpServletRequest requete = post(LOGIN, SITE, "{\"username\":\"m.ewane\",\"password\":\"x\"}");
                requete.addHeader("X-Forwarded-For", "203.0.113." + i);
                appeler(requete);
            }

            assertEquals(3, compteurs.compteurs.get("sodepa-auth-identifiants::" + SITE + "_m.ewane"));
        }
    }
}
