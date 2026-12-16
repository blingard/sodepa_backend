package com.sodepa.erp.ged.core.presentation.rest;

import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;

/**
 * Expose uniquement les capacités fonctionnelles activées du module GED (sans secret ni paramètre interne).
 */
@RestController
@RequestMapping({"/api/ged/capabilities", "/api/v1/ged/capabilities"})
@RequiredArgsConstructor
@Tag(name = "Capacités GED", description = "Introspection sécurisée des feature flags fonctionnels du module GED / GEC")
public class GedCapabilitiesController {

    private final GedProperties properties;
    private final GedIdentityPort identityPort;

    @GetMapping
    @PreAuthorize("hasAuthority('VIEW_DOCUMENT_GED')")
    @Operation(summary = "Lister les capacités fonctionnelles actives du module GED")
    public ResponseEntity<GedCapabilitiesResponse> getCapabilities() {
        identityPort.requirePermission("VIEW_DOCUMENT_GED");
        return ResponseEntity.ok(new GedCapabilitiesResponse(
                properties.getCourrier().isEnabled(),
                properties.getPublicPortal().isEnabled(),
                properties.getMultiTenant().isEnabled(),
                properties.getEditor().getProvider().name(),
                properties.getEditor().isExclusiveLock(),
                properties.getEditor().isWatermarkOnView(),
                properties.getSearch().getProvider().name(),
                properties.getSearch().isOcrEnabled(),
                properties.getSignature().getProvider().name(),
                properties.getSignature().isPublicVerifyEnabled(),
                properties.getAnalytics().getProvider().name(),
                properties.getStorage().getMaxFileSizeMb(),
                Arrays.stream(ConfidentialityLevel.values()).map(Enum::name).toList()
        ));
    }

    public record GedCapabilitiesResponse(
            boolean courrierEnabled,
            boolean publicPortalEnabled,
            boolean multiTenantEnabled,
            String editorProvider,
            boolean exclusiveLock,
            boolean watermarkOnView,
            String searchProvider,
            boolean ocrEnabled,
            String signatureProvider,
            boolean publicVerifyEnabled,
            String analyticsProvider,
            int maxFileSizeMb,
            List<String> confidentialityLevels
    ) {
    }
}
