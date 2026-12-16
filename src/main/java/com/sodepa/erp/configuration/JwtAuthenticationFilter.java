package com.sodepa.erp.configuration;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Composant applicatif `JwtAuthenticationFilter` du système ERP SODEPA.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final FilterBaseMethod filterBaseMethod;

    private static final String AUTHORIZATION_HEADER = "Authorization";
    private static final String CORRELATION_ID_HEADER = "X-Correlation-Id";
    private static final String BEARER_PREFIX = "Bearer ";
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        try {
            try {
                String requestPath = request.getRequestURI();
                log.debug("Processing JWT authentication for request path: {}", requestPath);
                boolean isPublicActuator = requestPath.equals("/actuator/health")
                        || requestPath.startsWith("/actuator/health/")
                        || requestPath.equals("/actuator/info");
                boolean isProtectedActuator = requestPath.startsWith("/actuator") && !isPublicActuator;
                if(requestPath.startsWith("/public") ||
                        requestPath.startsWith("/api/public/ged/") ||
                        requestPath.startsWith("/wopi/files/") ||
                        requestPath.equals(TrackingUserActionsFilter.ANNONCES_VISIO) ||
                        requestPath.equals(TrackingUserActionsFilter.LECTURE_VIDEO) ||
                        requestPath.startsWith("/swagger-ui") ||
                        requestPath.startsWith("/v3/api-docs") ||
                        requestPath.startsWith("/api-docs") ||
                        isPublicActuator ||
                        requestPath.equals("/api/auth/login") ||
                        requestPath.equals("/api/auth/refresh") ||
                        requestPath.equals("/api/auth/logout") ||
                        requestPath.equals("/api/auth/premier-mot-de-passe")) {
                    log.debug("Skipping JWT authentication for public or actuator endpoint: {}", requestPath);
                    filterChain.doFilter(request, response);
                    return;
                }
                String correlationId = request.getHeader(CORRELATION_ID_HEADER);
                if (!isProtectedActuator && (correlationId == null || correlationId.isBlank())) {
                    sendErrorResponse(response, HttpServletResponse.SC_BAD_REQUEST, "Correlation Id header not provided");
                    return;
                }
                String jwt = extractJwtFromRequest(request);
                if (jwt != null) {
                    filterBaseMethod.authenticateWithJwt(jwt);
                    log.debug("JWT authentication successful for request: {}", request.getRequestURI());
                } else {
                    log.debug("No JWT token found in request: {}", request.getRequestURI());
                }
            } catch (JwtException e) {
                log.error("JWT validation failed: {}", e.getMessage());
                sendErrorResponse(response, HttpServletResponse.SC_UNAUTHORIZED, "Invalid or expired token");
                return;
            } catch (Exception e) {
                log.error("Error processing JWT: {}", e.getMessage(), e);
                sendErrorResponse(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Internal server error");
                return;
            }

            filterChain.doFilter(request, response);
        } finally {
            org.slf4j.MDC.clear();
        }
    }

    private void sendErrorResponse(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(String.format("{\"error\": \"%s\"}", message));
    }

    /**
     * Extrait le JWT du header Authorization
     */
    private String extractJwtFromRequest(HttpServletRequest request) {
        String bearerToken = request.getHeader(AUTHORIZATION_HEADER);

        if (bearerToken != null && bearerToken.startsWith(BEARER_PREFIX)) {
            return bearerToken.substring(BEARER_PREFIX.length());
        }

        return null;
    }





}
