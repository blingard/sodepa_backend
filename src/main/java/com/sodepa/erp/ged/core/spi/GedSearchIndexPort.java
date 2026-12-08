package com.sodepa.erp.ged.core.spi;

import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Port SPI d'indexation et de recherche plein texte filtrée par ACL et confidentialité.
 */
public interface GedSearchIndexPort {

    void indexDocument(GedSearchDocument document);

    void deleteDocument(UUID documentId);

    GedSearchResultPage search(GedSearchQuery query);

    record GedSearchDocument(
            UUID documentId,
            String tenantId,
            String numeroChrono,
            String titre,
            String typeDocumentCode,
            DocumentLifecycleStatus statutCycleVie,
            ConfidentialityLevel niveauConfidentialite,
            String uniteEmettriceCode,
            String auteurId,
            String texteOcr,
            Map<String, Object> metadonnees,
            Set<String> allowedPrincipals,
            Set<String> deniedPrincipals,
            boolean publiclyExposed,
            Instant updatedAt
    ) {
    }

    record GedSearchQuery(
            String tenantId,
            String queryText,
            String typeDocumentCode,
            DocumentLifecycleStatus statutCycleVie,
            ConfidentialityLevel maxConfidentiality,
            Set<String> actorPrincipals,
            boolean publicOnly,
            int page,
            int size
    ) {
    }

    record GedSearchHit(
            UUID documentId,
            String numeroChrono,
            String titre,
            String typeDocumentCode,
            ConfidentialityLevel niveauConfidentialite,
            String highlightSnippet,
            double score
    ) {
    }

    record GedSearchResultPage(
            List<GedSearchHit> hits,
            long totalHits,
            int page,
            int size
    ) {
    }
}
