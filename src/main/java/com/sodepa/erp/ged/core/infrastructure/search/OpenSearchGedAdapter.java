package com.sodepa.erp.ged.core.infrastructure.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.spi.GedSearchIndexPort;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Adaptateur OpenSearch HTTP via Spring {@link RestClient} (sans dépendance OkHttp 5.x).
 * <p>
 * Enforce côté moteur le filtrage strict de confidentialité / ACL ({@code allowedPrincipals},
 * {@code must_not: deniedPrincipals}) et l'isolation {@code publiclyExposed=true} pour le portail
 * {@code PUBLIC_EXTERNE}, avec bascule transparente vers {@link PostgresGedSearchAdapter} lorsque
 * l'URL OpenSearch est vide ou temporairement indisponible.
 * </p>
 */
@Component("openSearchGedAdapter")
@Primary
@ConditionalOnProperty(prefix = "ged.search", name = "provider", havingValue = "opensearch", matchIfMissing = true)
@Slf4j
public class OpenSearchGedAdapter implements GedSearchIndexPort {

    private final GedProperties properties;
    private final PostgresGedSearchAdapter fallbackAdapter;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;
    private volatile boolean indexVerified = false;

    @Autowired
    public OpenSearchGedAdapter(
            GedProperties properties,
            PostgresGedSearchAdapter fallbackAdapter,
            ObjectMapper objectMapper
    ) {
        this(properties, fallbackAdapter, objectMapper, RestClient.create());
    }

    public OpenSearchGedAdapter(
            GedProperties properties,
            PostgresGedSearchAdapter fallbackAdapter,
            ObjectMapper objectMapper,
            RestClient restClient
    ) {
        this.properties = properties;
        this.fallbackAdapter = fallbackAdapter;
        this.objectMapper = objectMapper;
        this.restClient = restClient != null ? restClient : RestClient.create();
    }

    public boolean isRemoteConfigured() {
        String url = properties.getSearch().getOpensearchUrl();
        return url != null && !url.isBlank();
    }

    @Override
    public void indexDocument(GedSearchDocument document) {
        if (document == null || document.documentId() == null) {
            return;
        }
        fallbackAdapter.indexDocument(document);
        if (!isRemoteConfigured()) {
            return;
        }
        try {
            ensureIndexExists();
            String url = indexDocUrl(document.documentId());
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("documentId", document.documentId().toString());
            body.put("tenantId", document.tenantId());
            body.put("numeroChrono", document.numeroChrono());
            body.put("titre", document.titre());
            body.put("typeDocumentCode", document.typeDocumentCode());
            body.put("statutCycleVie", document.statutCycleVie() != null ? document.statutCycleVie().name() : null);
            body.put("niveauConfidentialite", document.niveauConfidentialite() != null ? document.niveauConfidentialite().name() : null);
            body.put("uniteEmettriceCode", document.uniteEmettriceCode());
            body.put("auteurId", document.auteurId());
            body.put("texteOcr", document.texteOcr() != null ? document.texteOcr() : "");
            body.put("metadonnees", document.metadonnees() != null ? document.metadonnees() : Map.of());
            body.put("allowedPrincipals", document.allowedPrincipals() != null ? document.allowedPrincipals() : List.of());
            body.put("deniedPrincipals", document.deniedPrincipals() != null ? document.deniedPrincipals() : List.of());
            body.put("publiclyExposed", document.publiclyExposed());
            body.put("updatedAt", document.updatedAt() != null ? document.updatedAt().toString() : null);

            String payload = objectMapper.writeValueAsString(body);
            applyAuth(restClient.put().uri(url))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            log.warn("[GED-OPENSEARCH] Indexation différée pour {} (repli PostgreSQL actif) : {}",
                    document.documentId(), ex.getMessage());
        }
    }

    @Override
    public void deleteDocument(UUID documentId) {
        if (documentId == null) {
            return;
        }
        fallbackAdapter.deleteDocument(documentId);
        if (!isRemoteConfigured()) {
            return;
        }
        try {
            applyAuth(restClient.delete().uri(indexDocUrl(documentId)))
                    .retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException.NotFound ignored) {
            // Document déjà absent d'OpenSearch.
        } catch (Exception ex) {
            log.warn("[GED-OPENSEARCH] Suppression index échouée pour {} : {}", documentId, ex.getMessage());
        }
    }

    @Override
    public GedSearchResultPage search(GedSearchQuery query) {
        if (!isRemoteConfigured()) {
            return fallbackAdapter.search(query);
        }
        try {
            int safePage = Math.max(0, query.page());
            int safeSize = Math.max(1, Math.min(query.size(), 100));
            String dsl = buildSearchDsl(query, safePage, safeSize);
            String searchUrl = baseUrl() + "/" + properties.getSearch().getOpensearchIndex().trim() + "/_search";

            String rawResponse = applyAuth(restClient.post().uri(searchUrl))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(dsl)
                    .retrieve()
                    .body(String.class);

            return parseSearchResponse(rawResponse, safePage, safeSize);
        } catch (Exception ex) {
            log.warn("[GED-OPENSEARCH] Requête OpenSearch indisponible, bascule PostgreSQL : {}", ex.getMessage());
            return fallbackAdapter.search(query);
        }
    }

    String buildSearchDsl(GedSearchQuery query, int safePage, int safeSize) throws Exception {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("from", safePage * safeSize);
        root.put("size", safeSize);

        List<Map<String, Object>> must = new ArrayList<>();
        if (query.queryText() != null && !query.queryText().isBlank()) {
            must.add(Map.of("multi_match", Map.of(
                    "query", query.queryText().trim(),
                    "fields", List.of("titre^3", "numeroChrono^4", "texteOcr^2", "metadonnees.*"),
                    "fuzziness", "AUTO"
            )));
        } else {
            must.add(Map.of("match_all", Map.of()));
        }

        List<Map<String, Object>> filters = new ArrayList<>();
        String safeTenant = (query.tenantId() != null && !query.tenantId().isBlank())
                ? query.tenantId().trim()
                : "default";
        filters.add(Map.of("term", Map.of("tenantId", safeTenant)));

        if (query.typeDocumentCode() != null && !query.typeDocumentCode().isBlank()) {
            filters.add(Map.of("term", Map.of("typeDocumentCode", query.typeDocumentCode().trim())));
        }
        if (query.statutCycleVie() != null) {
            filters.add(Map.of("term", Map.of("statutCycleVie", query.statutCycleVie().name())));
        }

        List<Map<String, Object>> mustNot = new ArrayList<>();
        if (query.publicOnly()) {
            filters.add(Map.of("term", Map.of("publiclyExposed", true)));
            filters.add(Map.of("term", Map.of("niveauConfidentialite", ConfidentialityLevel.PUBLIC_EXTERNE.name())));
        } else {
            List<String> principals = query.actorPrincipals() != null
                    ? new ArrayList<>(query.actorPrincipals())
                    : List.of("__NO_PRINCIPAL__");
            if (principals.isEmpty()) {
                principals = List.of("__NO_PRINCIPAL__");
            }
            filters.add(Map.of("terms", Map.of("allowedPrincipals", principals)));
            mustNot.add(Map.of("terms", Map.of("deniedPrincipals", principals)));
        }

        Map<String, Object> boolMap = new LinkedHashMap<>();
        boolMap.put("must", must);
        boolMap.put("filter", filters);
        if (!mustNot.isEmpty()) {
            boolMap.put("must_not", mustNot);
        }

        root.put("query", Map.of("bool", boolMap));
        root.put("highlight", Map.of(
                "encoder", "html",
                "pre_tags", List.of("<mark>"),
                "post_tags", List.of("</mark>"),
                "fields", Map.of(
                        "texteOcr", Map.of("fragment_size", 180, "number_of_fragments", 2),
                        "titre", Map.of(),
                        "numeroChrono", Map.of()
                )
        ));

        return objectMapper.writeValueAsString(root);
    }

    private GedSearchResultPage parseSearchResponse(String rawJson, int page, int size) throws Exception {
        if (rawJson == null || rawJson.isBlank()) {
            return new GedSearchResultPage(List.of(), 0L, page, size);
        }
        JsonNode root = objectMapper.readTree(rawJson);
        JsonNode hitsObj = root.path("hits");
        long total = hitsObj.path("total").path("value").asLong(0L);
        List<GedSearchHit> items = new ArrayList<>();

        for (JsonNode hitNode : hitsObj.path("hits")) {
            JsonNode src = hitNode.path("_source");
            String docIdStr = src.path("documentId").asText(null);
            if (docIdStr == null || docIdStr.isBlank()) {
                continue;
            }
            String confStr = src.path("niveauConfidentialite").asText("PUBLIC_INTERNE");
            ConfidentialityLevel level;
            try {
                level = ConfidentialityLevel.valueOf(confStr);
            } catch (IllegalArgumentException ex) {
                level = ConfidentialityLevel.PUBLIC_INTERNE;
            }

            String snippet = extractHighlight(hitNode.path("highlight"), src.path("titre").asText(""));
            items.add(new GedSearchHit(
                    UUID.fromString(docIdStr),
                    src.path("numeroChrono").asText(""),
                    src.path("titre").asText(""),
                    src.path("typeDocumentCode").asText("INCONNU"),
                    level,
                    snippet,
                    hitNode.path("_score").isNumber() ? hitNode.path("_score").asDouble() : 1.0
            ));
        }

        return new GedSearchResultPage(items, total, page, size);
    }

    private static String extractHighlight(JsonNode highlightNode, String fallbackTitle) {
        for (String field : List.of("texteOcr", "titre", "numeroChrono")) {
            JsonNode arr = highlightNode.path(field);
            if (arr.isArray() && !arr.isEmpty()) {
                return arr.get(0).asText("");
            }
        }
        return PostgresGedSearchAdapter.escapeHtml(fallbackTitle);
    }

    private void ensureIndexExists() throws Exception {
        if (indexVerified) {
            return;
        }
        String indexUrl = baseUrl() + "/" + properties.getSearch().getOpensearchIndex().trim();
        try {
            applyAuth(restClient.head().uri(indexUrl)).retrieve().toBodilessEntity();
            indexVerified = true;
        } catch (HttpClientErrorException.NotFound notFound) {
            Map<String, Object> props = new LinkedHashMap<>();
            props.put("documentId", Map.of("type", "keyword"));
            props.put("tenantId", Map.of("type", "keyword"));
            props.put("numeroChrono", Map.of("type", "text", "fields", Map.of("keyword", Map.of("type", "keyword"))));
            props.put("titre", Map.of("type", "text"));
            props.put("typeDocumentCode", Map.of("type", "keyword"));
            props.put("statutCycleVie", Map.of("type", "keyword"));
            props.put("niveauConfidentialite", Map.of("type", "keyword"));
            props.put("uniteEmettriceCode", Map.of("type", "keyword"));
            props.put("auteurId", Map.of("type", "keyword"));
            props.put("texteOcr", Map.of("type", "text"));
            props.put("allowedPrincipals", Map.of("type", "keyword"));
            props.put("deniedPrincipals", Map.of("type", "keyword"));
            props.put("publiclyExposed", Map.of("type", "boolean"));
            props.put("updatedAt", Map.of("type", "date"));

            String mappingJson = objectMapper.writeValueAsString(Map.of("mappings", Map.of("properties", props)));
            applyAuth(restClient.put().uri(indexUrl))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(mappingJson)
                    .retrieve()
                    .toBodilessEntity();
            indexVerified = true;
        }
    }

    private <S extends RestClient.RequestHeadersSpec<?>> S applyAuth(S spec) {
        String user = properties.getSearch().getOpensearchUsername();
        String pass = properties.getSearch().getOpensearchPassword();
        if (user != null && !user.isBlank()) {
            String token = Base64.getEncoder().encodeToString(
                    (user + ":" + (pass != null ? pass : "")).getBytes(StandardCharsets.UTF_8));
            spec.header("Authorization", "Basic " + token);
        }
        return spec;
    }

    private String baseUrl() {
        String raw = properties.getSearch().getOpensearchUrl().trim();
        return raw.endsWith("/") ? raw.substring(0, raw.length() - 1) : raw;
    }

    private String indexDocUrl(UUID documentId) {
        return baseUrl() + "/" + properties.getSearch().getOpensearchIndex().trim()
                + "/_doc/" + documentId + "?refresh=wait_for";
    }
}
