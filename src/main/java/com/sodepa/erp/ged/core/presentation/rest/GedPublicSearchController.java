package com.sodepa.erp.ged.core.presentation.rest;

import com.sodepa.erp.ged.core.application.GedSearchService;
import com.sodepa.erp.ged.core.application.GedSearchService.PublicSearchPageResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Recherche publique plein texte exclusivement restreinte aux actes {@code PUBLIC_EXTERNE}
 * validés en PDF/A-2b lorsque {@code ged.public-portal.enabled=true} (fail-closed : 404 sinon).
 */
@RestController
@RequestMapping("/api/public/ged/search")
@RequiredArgsConstructor
@Tag(name = "GED — Recherche Portail Public", description = "Recherche publique sécurisée des actes PUBLIC_EXTERNE publiés")
public class GedPublicSearchController {

    private final GedSearchService searchService;

    @GetMapping
    @Operation(summary = "Rechercher dans les actes PUBLIC_EXTERNE officiels publiés")
    public ResponseEntity<PublicSearchPageResult> searchPublic(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String typeDocumentCode,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok()
                .header("X-Content-Type-Options", "nosniff")
                .body(searchService.searchPublic(q, typeDocumentCode, page, size));
    }
}
