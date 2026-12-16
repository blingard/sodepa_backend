package com.sodepa.erp.configuration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.audit.application.usecase.AuditEventPublisher;
import com.sodepa.erp.share.*;
import com.sodepa.erp.utils.UserManagementEnginePort;
import com.sodepa.erp.utils.UserOutput;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponseWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.nio.charset.StandardCharsets;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Composant applicatif `TrackingUserActionsFilter` du système ERP SODEPA.
 */
@Configuration
@RequiredArgsConstructor
@Slf4j
public class TrackingUserActionsFilter implements HandlerInterceptor {


    private final FilterBaseMethod filterBaseMethod;
    private final UtilsService utilsService;
    private final AuditEventPublisher auditEventPublisher;
    private final JwtDecoder jwtDecoder;
    private final UserManagementEnginePort userManagementEnginePort;
    private final ObjectMapper objectMapper;


    private RequestTrackingEvent buildEvent(String correlationId,
                                            ContentCachingRequestWrapper request,
                                            ContentCachingResponseWrapper response,
                                            long durationMs, String requestPath) {
        UserData userData = null;
        // Ces deux routes publiques ouvrent une session : l'identité se lit
        // dans le jeton qu'elles rendent, la requête n'en portant pas.
        if ((requestPath.startsWith("/api/auth/login")
                || requestPath.equals("/api/auth/premier-mot-de-passe"))
                && response.getStatus() == 200) {
            String token = extractAccessTokenFromResponse(response);
            if (token != null) {
                try {
                    userData = filterBaseMethod.getUser(token);
                } catch (RuntimeException ignored) {
                }
            }
        } else {
            // Une requête anonyme est un cas normal sur les points d'entrée
            // publics : la tracer sous « ANONYMOUS » vaut mieux que de faire
            // échouer une requête par ailleurs réussie.
            try {
                userData = utilsService.getCurrentUserData();
            } catch (RuntimeException e) {
                userData = null;
            }
        }

        if (userData == null) {
            userData = new UserData(
                    "ANONYMOUS",
                    "ANONYMOUS",
                    "ANONYMOUS",
                    java.util.Collections.emptySet(),
                    "ANONYMOUS",
                    java.util.Collections.emptySet(),
                    "NO_SESSION",
                    "",
                    "ANONYMOUS",
                    Collections.emptySet()
            );
        }

        return new RequestTrackingEvent(
                correlationId,
                userData.sessionId(),
                Instant.now(),
                request.getMethod(),
                request.getRequestURI(),
                masquerParametres(request.getQueryString()),
                request.getRemoteAddr(),
                userData.name(),
                userData.userId(),
                extractHeaders(request),
                contenuATaire(requestPath) ? null : contenuOuMention(() -> extractRequestBody(request)),
                response.getStatus(),
                extractResponseHeaders(response),
                contenuATaire(requestPath) ? null : contenuOuMention(() -> extractResponseBody(response)),
                durationMs
        );
    }

    private String extractAccessTokenFromResponse(ContentCachingResponseWrapper response) {
        byte[] content = response.getContentAsByteArray();
        if (content.length == 0) {
            return null;
        }
        try {
            JsonNode root = objectMapper.readTree(content);
            JsonNode tokenNode = root.get("access_token");
            return tokenNode != null && !tokenNode.isNull() ? tokenNode.asText() : null;
        } catch (Exception e) {
            log.error("Échec du parsing du body de réponse pour extraire l'access_token: {}", e.getMessage());
            return null;
        }
    }

    private UserData getUserDataFromJwt(String token) {
        try {
            Jwt jwt = jwtDecoder.decode(token);
            Map<String, Object> claims = jwt.getClaims();
            String userId = claims.get("USER_ID") != null
                    ? claims.get("USER_ID").toString()
                    : null;
            if (userId == null) {
                return null;
            }
            UserOutput userOutput = userManagementEnginePort.getUserById(UUID.fromString(userId));
            Set<PosteDto> postes = userManagementEnginePort.getUserAllActivePosteByUserId(UUID.fromString(userId));
            Set<PosteData> posteData = postes.stream()
                    .map(PosteData::fromDto)
                    .collect(Collectors.toSet());
            return new UserData(
                    userOutput.username(),
                    userOutput.nom() + " " + userOutput.prenom(),
                    userOutput.id().toString(),
                    userOutput.telephones(),
                    userOutput.email(),
                    userOutput.permissions(),
                    jwt.getClaimAsString("sid"),
                    jwt.getTokenValue(),
                    jwt.getSubject(),
                    posteData
            );
        } catch (Exception e) {
            log.error("Failed to extract user data from JWT", e);
            return null;
        }
    }


    private String extractRequestBody(ContentCachingRequestWrapper request) {
        byte[] content = request.getContentAsByteArray();
        if (content.length == 0) {
            return null;
        }
        String body = new String(content, 0, Math.min(content.length, GlobalConstants.MAX_BODY_SIZE), StandardCharsets.UTF_8);
        return maskSensitiveData(body);
    }

    private String extractResponseBody(ContentCachingResponseWrapper response) {
        byte[] content = response.getContentAsByteArray();
        if (content.length == 0) {
            return null;
        }
        String body = new String(content, 0, Math.min(content.length, GlobalConstants.MAX_BODY_SIZE), StandardCharsets.UTF_8);
        return maskSensitiveData(body);
    }

    private String extractHeaders(HttpServletRequest request) {
        Enumeration<String> names = request.getHeaderNames();
        StringBuilder sb = new StringBuilder();
        while (names != null && names.hasMoreElements()) {
            String name = names.nextElement();
            // On ne trace jamais le token brut
            String value = "authorization".equalsIgnoreCase(name) ? "***" : request.getHeader(name);
            sb.append(name).append(": ").append(value).append("; ");
        }
        return sb.toString();
    }

    private String extractResponseHeaders(HttpServletResponse response) {
        return response.getHeaderNames().stream()
                .map(name -> name + ": " + response.getHeader(name))
                .collect(Collectors.joining("; "));
    }

    /**
     * Clés JSON masquées : toute clé qui contient « password », « motDePasse »
     * ou « secret » ({@code motDePasseProvisoire}, {@code nouveauMotDePasse}…,
     * #219), et les jetons, sous leurs deux écritures ({@code refresh_token},
     * {@code refreshToken}). La valeur s'arrête au premier guillemet non
     * échappé, ou à la fin du texte si le corps a été tronqué.
     *
     * <p>Quantificateurs possessifs obligatoires : avec une alternative répétée
     * ordinaire, une valeur d'un ou deux milliers de caractères épuisait la pile
     * ({@link StackOverflowError}) et la requête échappait à l'audit.</p>
     */
    private static final java.util.regex.Pattern CHAMP_SENSIBLE = java.util.regex.Pattern.compile(
            "(?is)(\"[^\"]*(?:password|motdepasse|secret)[^\"]*\"|\"(?:access|refresh|id)_?token\")"
                    + "(\\s*:\\s*\")(?:[^\"\\\\]++|\\\\.)*+(\"|\\\\?\\z)");

    private static final java.util.regex.Pattern JETON_EN_PARAMETRE = java.util.regex.Pattern.compile(
            "(?i)((?:^|&)(?:access|refresh|id)_?token=)[^&]*");

    private static final String CONTENU_NON_TRACE = "[contenu non tracé]";

    /** Masque un jeton passé dans l'adresse (WOPI) : il ouvre le document à qui le lit. */
    static String masquerParametres(String query) {
        return query == null ? null : JETON_EN_PARAMETRE.matcher(query).replaceAll("$1***");
    }

    /**
     * Contenus jamais copiés dans l'audit : identifiants et jetons des routes
     * d'authentification, courrier des boîtes de messagerie, que seuls leurs
     * titulaires lisent, discussions instantanées, et liens des invités externes. L'événement reste : auteur, méthode, adresse
     * appelée (boîte et message compris), statut.
     */
    static boolean contenuATaire(String chemin) {
        return chemin != null && (sousChemin(chemin, "/api/auth") || sousChemin(chemin, "/api/v1/messagerie/moi")
                || sousChemin(chemin, "/api/v1/discussions") || sousChemin(chemin, "/api/v1/visio"));
    }

    private static boolean sousChemin(String chemin, String racine) {
        return chemin.equals(racine) || chemin.startsWith(racine + "/");
    }

    /**
     * Chemin décodé, celui que Spring a routé : l'adresse brute peut en cacher
     * un autre ({@code /api/%61uth/login}).
     */
    private static String cheminRoute(HttpServletRequest request) {
        String chemin = request.getServletPath();
        return chemin == null || chemin.isEmpty() ? request.getRequestURI() : chemin;
    }

    /** Un contenu qu'on ne sait pas masquer ne fait jamais perdre l'événement d'audit. */
    static String contenuOuMention(java.util.function.Supplier<String> contenu) {
        try {
            return contenu.get();
        } catch (RuntimeException | StackOverflowError e) {
            log.warn("Contenu HTTP non tracé ({}) : l'événement d'audit est conservé", e.getClass().getSimpleName());
            return CONTENU_NON_TRACE;
        }
    }

    /**
     * Masque les champs sensibles (mot de passe, tokens, etc.) dans le body avant envoi à ClickHouse.
     */
    static String maskSensitiveData(String body) {
        if (body == null) {
            return null;
        }
        return CHAMP_SENSIBLE.matcher(body).replaceAll("$1$2***$3");
    }

    /**
     * Exige l'en-tête de corrélation <em>avant</em> d'exécuter l'opération.
     * Seules exceptions : les appels WOPI du serveur d'édition, les annonces du
     * serveur vidéo et le lecteur vidéo du navigateur, qui ne savent pas porter cet
     * en-tête ; on leur en attribue un.
     */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        request.setAttribute("startTime", System.currentTimeMillis());

        String correlationId = request.getHeader(GlobalConstants.CORRELATION_ID_HEADER);
        if (correlationId == null || correlationId.isBlank()) {
            String chemin = cheminRoute(request);
            if (!appelWopi(chemin) && !ANNONCES_VISIO.equals(chemin) && !LECTURE_VIDEO.equals(chemin)) {
                throw new RequeteInvalideException(GlobalConstants.CORRELATION_ID_HEADER_ERROR);
            }
            correlationId = (appelWopi(chemin) ? "WOPI-" : "VISIO-") + UUID.randomUUID();
            request.setAttribute(ATTRIBUT_CORRELATION, correlationId);
        }
        response.setHeader(GlobalConstants.CORRELATION_ID_HEADER, correlationId);
        return true;
    }

    private static final String ATTRIBUT_CORRELATION = "correlationIdAttribue";

    /** Où le serveur vidéo annonce arrivées, départs et fins d'appel, sous sa propre signature. */
    static final String ANNONCES_VISIO = "/api/v1/visio/annonces";

    /**
     * Relue toutes les quelques secondes par un invité externe qui attend d'entrer en réunion : seuls ses échecs
     * sont tracés. Sa demande et son entrée, elles, le sont toujours.
     */
    static final String ATTENTE_VISIO = "/api/v1/visio/invitation/consultation";

    /**
     * Lue par petits morceaux par le lecteur du navigateur, qui ne sait pas porter l'en-tête. L'ouverture de la
     * vidéo est tracée dans la GED ; ici, seuls les échecs le sont.
     */
    static final String LECTURE_VIDEO = "/api/v1/visio/enregistrements/telecharger";

    /** Appels du serveur d'édition (Collabora) vers l'hôte WOPI. */
    static boolean appelWopi(String chemin) {
        return chemin != null && chemin.startsWith("/wopi/");
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, @Nullable Exception ex) throws Exception {
        try {
            if (Boolean.TRUE.equals(request.getAttribute("auditLogged"))) {
                return;
            }
            request.setAttribute("auditLogged", Boolean.TRUE);

            String requestPath = cheminRoute(request);
            if ((ATTENTE_VISIO.equals(requestPath) || LECTURE_VIDEO.equals(requestPath))
                    && response.getStatus() < 400) {
                return;
            }
            String correlationId = request.getHeader(GlobalConstants.CORRELATION_ID_HEADER);
            if ((correlationId == null || correlationId.isBlank())
                    && request.getAttribute(ATTRIBUT_CORRELATION) instanceof String attribue) {
                correlationId = attribue;
            }
            if (correlationId == null || correlationId.isBlank()) {
                correlationId = "MISSING_CID_" + UUID.randomUUID();
            }

            long start = 0;
            Object startAttr = request.getAttribute("startTime");
            if (startAttr instanceof Long l) {
                start = l;
            }
            long duration = start > 0 ? System.currentTimeMillis() - start : 0;

            ContentCachingRequestWrapper wrappedRequest = getRequestWrapper(request);
            ContentCachingResponseWrapper wrappedResponse = getResponseWrapper(response);

            RequestTrackingEvent event;
            if (wrappedRequest != null && wrappedResponse != null) {
                event = buildEvent(correlationId, wrappedRequest, wrappedResponse, duration, requestPath);
            } else {
                event = buildLightweightEvent(correlationId, request, response, duration);
            }
            auditEventPublisher.publishActivity(event);
        } catch (Exception trackingEx) {
            log.warn("Erreur non bloquante lors du suivi d'audit HTTP pour {}: {}", request.getRequestURI(), trackingEx.getMessage());
        } finally {
            org.slf4j.MDC.clear();
        }
    }

    private RequestTrackingEvent buildLightweightEvent(String correlationId,
                                                       HttpServletRequest request,
                                                       HttpServletResponse response,
                                                       long durationMs) {
        UserData userData = null;
        try {
            userData = utilsService.getCurrentUserData();
        } catch (RuntimeException ignored) {
        }
        return new RequestTrackingEvent(
                correlationId,
                userData != null ? userData.sessionId() : "NO_SESSION",
                Instant.now(),
                request.getMethod(),
                request.getRequestURI(),
                masquerParametres(request.getQueryString()),
                request.getRemoteAddr(),
                userData != null ? userData.name() : "ANONYMOUS",
                userData != null ? userData.userId() : "ANONYMOUS",
                extractHeaders(request),
                null,
                response.getStatus(),
                extractResponseHeaders(response),
                null,
                durationMs
        );
    }

    private ContentCachingRequestWrapper getRequestWrapper(HttpServletRequest request) {
        if (request instanceof ContentCachingRequestWrapper) {
            return (ContentCachingRequestWrapper) request;
        }
        while (request instanceof HttpServletRequestWrapper) {
            HttpServletRequest wrapped = (HttpServletRequest) ((HttpServletRequestWrapper) request).getRequest();
            if (wrapped instanceof ContentCachingRequestWrapper) {
                return (ContentCachingRequestWrapper) wrapped;
            }
            if (wrapped == request) {
                break;
            }
            request = wrapped;
        }
        return null;
    }

    private ContentCachingResponseWrapper getResponseWrapper(HttpServletResponse response) {
        if (response instanceof ContentCachingResponseWrapper) {
            return (ContentCachingResponseWrapper) response;
        }
        while (response instanceof HttpServletResponseWrapper) {
            HttpServletResponse wrapped = (HttpServletResponse) ((HttpServletResponseWrapper) response).getResponse();
            if (wrapped instanceof ContentCachingResponseWrapper) {
                return (ContentCachingResponseWrapper) wrapped;
            }
            if (wrapped == response) {
                break;
            }
            response = wrapped;
        }
        return null;
    }
}
