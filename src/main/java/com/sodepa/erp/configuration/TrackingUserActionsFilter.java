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
                request.getQueryString(),
                request.getRemoteAddr(),
                userData.name(),
                userData.userId(),
                extractHeaders(request),
                extractRequestBody(request),
                response.getStatus(),
                extractResponseHeaders(response),
                extractResponseBody(response),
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
     * Clés JSON masquées : toute clé qui contient « password » ou
     * « motDePasse » ({@code motDePasseProvisoire}, {@code nouveauMotDePasse}…,
     * #219), et les jetons. La valeur s'arrête au premier guillemet non
     * échappé : sans quoi un mot de passe contenant {@code \"} serait divulgué
     * au-delà de ce guillemet.
     */
    private static final java.util.regex.Pattern CHAMP_SENSIBLE = java.util.regex.Pattern.compile(
            "(?i)(\"[^\"]*(?:password|motdepasse)[^\"]*\"|\"(?:access_token|refresh_token|id_token)\")"
                    + "(\\s*:\\s*\")(?:[^\"\\\\]|\\\\.)*(\")");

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
     */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        request.setAttribute("startTime", System.currentTimeMillis());

        String correlationId = request.getHeader(GlobalConstants.CORRELATION_ID_HEADER);
        if (correlationId == null || correlationId.isBlank()) {
            throw new RequeteInvalideException(GlobalConstants.CORRELATION_ID_HEADER_ERROR);
        }
        response.setHeader(GlobalConstants.CORRELATION_ID_HEADER, correlationId);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, @Nullable Exception ex) throws Exception {
        try {
            if (Boolean.TRUE.equals(request.getAttribute("auditLogged"))) {
                return;
            }
            request.setAttribute("auditLogged", Boolean.TRUE);

            String requestPath = request.getRequestURI();
            String correlationId = request.getHeader(GlobalConstants.CORRELATION_ID_HEADER);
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
                request.getQueryString(),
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
