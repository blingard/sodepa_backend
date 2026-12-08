package com.sodepa.erp.ged.core.presentation.rest;

import com.sodepa.erp.ged.core.application.GedPublicPortalService;
import com.sodepa.erp.ged.core.application.GedPublicPortalService.PublicDocumentSummary;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Contrôleur public (sans session) exclusivement réservé aux PDF/A-2b officiels
 * publiés sous niveau {@code PUBLIC_EXTERNE} lorsque {@code ged.public-portal.enabled=true}.
 */
@RestController
@RequestMapping("/api/public/ged/documents")
@RequiredArgsConstructor
@Tag(name = "GED — Portail Public Externe", description = "Diffusion publique contrôlée des actes et communiqués PUBLIC_EXTERNE (PDF/A-2b)")
public class GedPublicPortalController {

    private final GedPublicPortalService publicPortalService;

    @GetMapping("/{publicSlug}")
    @Operation(summary = "Consulter les métadonnées publiques minimales d'un document PUBLIC_EXTERNE publié")
    public ResponseEntity<PublicDocumentSummary> getPublicSummary(
            @PathVariable String publicSlug,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok()
                .header("X-Content-Type-Options", "nosniff")
                .body(publicPortalService.getPublicSummary(publicSlug, httpRequest.getRemoteAddr()));
    }

    @GetMapping("/{publicSlug}/download")
    @Operation(summary = "Télécharger la version PDF/A-2b officielle d'un document PUBLIC_EXTERNE publié")
    public ResponseEntity<InputStreamResource> downloadPublicPdf(
            @PathVariable String publicSlug,
            HttpServletRequest httpRequest) {
        var download = publicPortalService.downloadOfficialPdfa(publicSlug, httpRequest.getRemoteAddr());
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.attachment().filename(download.filename()).build());
        headers.setContentLength(download.tailleOctets());
        headers.add("X-Content-Type-Options", "nosniff");
        headers.add("Content-Security-Policy", "default-src 'none'; sandbox");

        return ResponseEntity.ok().headers(headers).body(new InputStreamResource(download.stream()));
    }
}
