package com.sodepa.erp.configuration.ratelimit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.SequenceInputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

/**
 * Lit l'identifiant de connexion dans le corps des routes limitées par
 * adresse <em>et</em> identifiant ({@link ThrottleKeyType#PUBLIC_IP_AND_USERNAME}), pour
 * que {@link EndpointRateLimitInterceptor} puisse compter par compte (#225).
 *
 * <p>L'intercepteur passe avant le contrôleur, qui n'a pas encore lu le corps :
 * le filtre le lit donc lui-même et rend à la suite de la chaîne une requête
 * dont le corps se relit à l'identique. La lecture est bornée : au-delà de
 * {@link #TAILLE_MAX} octets, la suite du flux est rendue telle quelle et
 * aucun identifiant n'est retenu (le compteur par adresse s'applique seul).</p>
 *
 * <p>Placé juste après {@code ContentCachingFilter} : le journal d'audit
 * retrouve son enveloppe en remontant les enveloppes successives.</p>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class IdentifiantConnexionFilter extends OncePerRequestFilter {

    /** Attribut de requête qui porte l'identifiant lu, en minuscules. */
    public static final String ATTRIBUT_IDENTIFIANT = IdentifiantConnexionFilter.class.getName() + ".identifiant";

    /** Un corps de connexion tient en quelques centaines d'octets. */
    static final int TAILLE_MAX = 16 * 1024;

    private static final ObjectMapper JSON = new ObjectMapper();

    private final EndpointThrottleProperties properties;
    private final AntPathMatcher chemins = new AntPathMatcher();

    public IdentifiantConnexionFilter(EndpointThrottleProperties properties) {
        this.properties = properties;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!properties.isEnabled() || !"POST".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String chemin = chemin(request);
        List<EndpointThrottleProperties.Rule> regles = properties.getRules();
        if (regles == null) {
            return true;
        }
        for (EndpointThrottleProperties.Rule regle : regles) {
            if (ThrottleKeyType.PUBLIC_IP_AND_USERNAME.equals(regle.getKeyType()) && regle.getPathPatterns() != null
                    && regle.getPathPatterns().stream().anyMatch(motif -> chemins.match(motif, chemin))) {
                return false;
            }
        }
        return true;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        InputStream source = request.getInputStream();
        byte[] debut = source.readNBytes(TAILLE_MAX + 1);
        boolean tronque = debut.length > TAILLE_MAX;
        if (!tronque) {
            String identifiant = identifiant(debut);
            if (identifiant != null) {
                request.setAttribute(ATTRIBUT_IDENTIFIANT, identifiant);
            }
        }
        chain.doFilter(new CorpsRelu(request, debut, tronque ? source : null), response);
    }

    /** L'identifiant du corps JSON, en minuscules comme Keycloak le range ; {@code null} s'il manque. */
    static String identifiant(byte[] corps) {
        try {
            JsonNode noeud = JSON.readTree(corps);
            JsonNode valeur = noeud == null ? null : noeud.get("username");
            if (valeur == null || !valeur.isTextual() || valeur.asText().isBlank()) {
                return null;
            }
            return valeur.asText().trim().toLowerCase(Locale.ROOT);
        } catch (IOException e) {
            // Corps illisible : la validation répondra 400, le compteur par adresse s'applique seul.
            return null;
        }
    }

    private static String chemin(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contexte = request.getContextPath();
        return contexte != null && !contexte.isEmpty() && uri.startsWith(contexte) ? uri.substring(contexte.length()) : uri;
    }

    /** Requête dont le corps se relit : les octets déjà lus, puis le reste du flux d'origine s'il y en a un. */
    static final class CorpsRelu extends HttpServletRequestWrapper {

        private final byte[] debut;
        private final InputStream suite;
        private boolean lu;

        CorpsRelu(HttpServletRequest request, byte[] debut, InputStream suite) {
            super(request);
            this.debut = debut;
            this.suite = suite;
        }

        @Override
        public ServletInputStream getInputStream() {
            if (lu) {
                throw new IllegalStateException("Le corps de la requête a déjà été lu.");
            }
            lu = true;
            InputStream flux = suite == null
                    ? new ByteArrayInputStream(debut)
                    : new SequenceInputStream(new ByteArrayInputStream(debut), suite);
            return new ServletInputStream() {
                private boolean fini;

                @Override
                public int read() throws IOException {
                    int octet = flux.read();
                    fini = octet < 0;
                    return octet;
                }

                @Override
                public int read(byte[] b, int off, int len) throws IOException {
                    int n = flux.read(b, off, len);
                    fini = n < 0;
                    return n;
                }

                @Override
                public boolean isFinished() {
                    return fini;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener listener) {
                    throw new UnsupportedOperationException("Lecture asynchrone non prise en charge.");
                }
            };
        }

        @Override
        public BufferedReader getReader() {
            String encodage = getCharacterEncoding();
            Charset jeu = encodage == null ? StandardCharsets.UTF_8 : Charset.forName(encodage);
            return new BufferedReader(new InputStreamReader(getInputStream(), jeu));
        }
    }
}
