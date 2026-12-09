package com.sodepa.erp.ged.core.presentation.rest;

import com.sodepa.erp.ged.core.application.GedPublicVerifyService;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.PublicVerifyCertificateResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Contrôleur public (sans session) de vérification QR Code PAdES.
 * Fail-closed : retourne {@code 404 NOT_FOUND} tant que {@code ged.signature.public-verify-enabled=false}.
 */
@RestController
@RequestMapping("/api/public/ged/verify")
@RequiredArgsConstructor
@Tag(name = "GED — Vérification Publique QR Code", description = "Authentification cryptographique publique des documents scellés PAdES")
public class GedPublicVerifyController {

    private final GedPublicVerifyService verifyService;

    @GetMapping("/{code}")
    @Operation(summary = "Vérifier l'authenticité cryptographique d'un document signé via son code QR")
    public ResponseEntity<PublicVerifyCertificateResponse> verifyByCode(
            @PathVariable String code,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok()
                .header("X-Content-Type-Options", "nosniff")
                .header("Cache-Control", "no-store")
                .body(verifyService.verifyByCode(code, httpRequest.getRemoteAddr()));
    }
}
