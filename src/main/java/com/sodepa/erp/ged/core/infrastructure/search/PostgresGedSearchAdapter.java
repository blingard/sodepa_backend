package com.sodepa.erp.ged.core.infrastructure.search;

import com.sodepa.erp.ged.core.application.GedDossierService;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.GedAclTargetType;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAclEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentVersionEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDossierEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAclRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentVersionRepository;
import com.sodepa.erp.ged.core.spi.GedDirectoryPort;
import com.sodepa.erp.ged.core.spi.GedSearchIndexPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Implémentation de repli PostgreSQL du port {@link GedSearchIndexPort}.
 * <p>
 * Garantit un fonctionnement complet de la recherche plein texte, du surlignage HTML échappé
 * ({@code <mark>...</mark>}) et du cloisonnement ACL / {@code PUBLIC_EXTERNE} lorsqu'OpenSearch
 * est désactivé ou temporairement injoignable.
 * </p>
 */
@Component("postgresGedSearchAdapter")
@RequiredArgsConstructor
public class PostgresGedSearchAdapter implements GedSearchIndexPort {

    private static final int SNIPPET_RADIUS = 80;

    private final GedDocumentRepository documentRepository;
    private final GedDocumentVersionRepository versionRepository;
    private final GedAclRepository aclRepository;
    private final GedDossierService dossierService;
    private final GedDirectoryPort directoryPort;

    private final Map<UUID, GedSearchDocument> indexedCache = new ConcurrentHashMap<>();

    @Override
    public void indexDocument(GedSearchDocument document) {
        if (document != null && document.documentId() != null) {
            indexedCache.put(document.documentId(), document);
        }
    }

    @Override
    public void deleteDocument(UUID documentId) {
        if (documentId != null) {
            indexedCache.remove(documentId);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public GedSearchResultPage search(GedSearchQuery query) {
        String safeTenant = (query.tenantId() != null && !query.tenantId().isBlank())
                ? query.tenantId().trim()
                : "default";
        int safePage = Math.max(0, query.page());
        int safeSize = Math.max(1, Math.min(query.size(), 100));

        List<GedDocumentEntity> docs = documentRepository.findByTenantId(safeTenant);
        List<String> terms = tokenizeTerms(query.queryText());
        Instant now = Instant.now();

        record ScoredHit(GedSearchHit hit, Instant updatedAt) {
        }
        List<ScoredHit> matched = new ArrayList<>();

        for (GedDocumentEntity doc : docs) {
            if (query.typeDocumentCode() != null && !query.typeDocumentCode().isBlank()
                    && (doc.getTypeDocument() == null
                    || !query.typeDocumentCode().trim().equalsIgnoreCase(doc.getTypeDocument().getCode()))) {
                continue;
            }
            if (query.statutCycleVie() != null && doc.getStatutCycleVie() != query.statutCycleVie()) {
                continue;
            }
            if (query.maxConfidentiality() != null && doc.getNiveauConfidentialite() != null
                    && doc.getNiveauConfidentialite().level() > query.maxConfidentiality().level()) {
                continue;
            }

            GedDocumentVersionEntity currentVersion = doc.getVersionCouranteId() != null
                    ? versionRepository.findByDocumentIdAndId(doc.getId(), doc.getVersionCouranteId()).orElse(null)
                    : null;

            boolean publicExposed = isPubliclyExposed(doc, currentVersion);
            if (query.publicOnly() && !publicExposed) {
                continue;
            }

            if (!query.publicOnly() && !matchesPrincipals(doc, query.actorPrincipals(), now)) {
                continue;
            }

            String textOcr = resolveDocumentText(doc, currentVersion);
            String metadataFlat = flattenMetadata(doc.getMetadonnees());
            double score = computeScore(doc, textOcr, metadataFlat, terms);
            if (!terms.isEmpty() && score <= 0.0) {
                continue;
            }

            String snippet = buildHighlightSnippet(doc.getTitre(), textOcr, metadataFlat, terms);
            Instant updatedAt = doc.getModifieLe() != null ? doc.getModifieLe() : doc.getCreeLe();

            matched.add(new ScoredHit(
                    new GedSearchHit(
                            doc.getId(),
                            doc.getNumeroChrono(),
                            doc.getTitre(),
                            doc.getTypeDocument() != null ? doc.getTypeDocument().getCode() : "INCONNU",
                            doc.getNiveauConfidentialite(),
                            snippet,
                            score > 0 ? score : 1.0
                    ),
                    updatedAt
            ));
        }

        matched.sort(Comparator.<ScoredHit>comparingDouble(h -> h.hit().score()).reversed()
                .thenComparing(ScoredHit::updatedAt, Comparator.nullsLast(Comparator.reverseOrder())));

        long total = matched.size();
        int from = Math.min(safePage * safeSize, matched.size());
        int to = Math.min(from + safeSize, matched.size());
        List<GedSearchHit> pageHits = matched.subList(from, to).stream().map(ScoredHit::hit).toList();

        return new GedSearchResultPage(pageHits, total, safePage, safeSize);
    }

    private String resolveDocumentText(GedDocumentEntity doc, GedDocumentVersionEntity currentVersion) {
        if (currentVersion != null && currentVersion.getTexteExtrait() != null && !currentVersion.getTexteExtrait().isBlank()) {
            return currentVersion.getTexteExtrait();
        }
        if (currentVersion != null && currentVersion.getTexteExtraitRef() != null) {
            return currentVersion.getTexteExtraitRef();
        }
        GedSearchDocument cached = indexedCache.get(doc.getId());
        return cached != null && cached.texteOcr() != null ? cached.texteOcr() : "";
    }

    private boolean matchesPrincipals(GedDocumentEntity doc, Set<String> actorPrincipals, Instant now) {
        if (actorPrincipals == null || actorPrincipals.isEmpty()) {
            return false;
        }
        GedSearchDocument cached = indexedCache.get(doc.getId());
        if (cached != null) {
            if (cached.deniedPrincipals() != null) {
                for (String p : actorPrincipals) {
                    if (cached.deniedPrincipals().contains(p)) {
                        return false;
                    }
                }
            }
            if (cached.allowedPrincipals() != null) {
                for (String p : actorPrincipals) {
                    if (cached.allowedPrincipals().contains(p)) {
                        return true;
                    }
                }
            }
            return false;
        }

        // Calcul direct depuis la base lorsque l'entrée n'est pas encore en cache mémoire
        PrincipalSets sets = computePrincipalSets(doc, now);
        for (String p : actorPrincipals) {
            if (sets.denied().contains(p)) {
                return false;
            }
        }
        for (String p : actorPrincipals) {
            if (sets.allowed().contains(p)) {
                return true;
            }
        }
        return false;
    }

    public PrincipalSets computePrincipalSets(GedDocumentEntity doc, Instant now) {
        List<GedDossierEntity> ancestors = dossierService.getAncestorChain(doc.getTenantId(), doc.getDossier());
        List<GedAclEntity> allAcls = new ArrayList<>(aclRepository.findByCibleTypeAndCibleId(GedAclTargetType.DOCUMENT, doc.getId()));
        if (!ancestors.isEmpty()) {
            List<UUID> folderIds = ancestors.stream().map(GedDossierEntity::getId).toList();
            allAcls.addAll(aclRepository.findByCibleTypeAndCibleIdIn(GedAclTargetType.DOSSIER, folderIds));
        }

        Set<UUID> effectiveFolderIds = new HashSet<>();
        for (int i = ancestors.size() - 1; i >= 0; i--) {
            GedDossierEntity folder = ancestors.get(i);
            effectiveFolderIds.add(folder.getId());
            if (!folder.isHeriteAcl()) {
                break;
            }
        }
        UUID immediateFolderId = ancestors.isEmpty() ? null : ancestors.get(ancestors.size() - 1).getId();

        Set<String> allowed = new HashSet<>();
        Set<String> denied = new HashSet<>();
        ConfidentialityLevel level = doc.getNiveauConfidentialite();

        for (GedAclEntity acl : allAcls) {
            if (acl.getExpireLe() != null && !acl.getExpireLe().isAfter(now)) {
                continue;
            }
            boolean inScope = (acl.getCibleType() == GedAclTargetType.DOCUMENT && doc.getId().equals(acl.getCibleId()))
                    || (acl.getCibleType() == GedAclTargetType.DOSSIER && effectiveFolderIds.contains(acl.getCibleId()));
            if (!inScope) {
                continue;
            }
            String token = acl.getPrincipalType().name() + ":" + acl.getPrincipalId();
            if (acl.isDeny()) {
                denied.add(token);
            } else if (level == ConfidentialityLevel.TRES_CONFIDENTIEL) {
                boolean strictTarget = (acl.getCibleType() == GedAclTargetType.DOCUMENT)
                        || (immediateFolderId != null && immediateFolderId.equals(acl.getCibleId()));
                boolean strictPrincipal = acl.getPrincipalType().name().equals("USER")
                        || acl.getPrincipalType().name().equals("POSTE");
                if (strictTarget && strictPrincipal) {
                    allowed.add(token);
                }
            } else {
                allowed.add(token);
            }
        }

        if (doc.getAuteurId() != null && doc.getStatutCycleVie() != null && doc.getStatutCycleVie().allowsEditing()) {
            allowed.add("USER:" + doc.getAuteurId());
        }
        if (level == ConfidentialityLevel.RESTREINT_UNITE) {
            if (doc.getAuteurId() != null) {
                allowed.add("USER:" + doc.getAuteurId());
            }
            if (doc.getUniteEmettriceCode() != null && !doc.getUniteEmettriceCode().isBlank()) {
                allowed.add("UNIT:" + doc.getUniteEmettriceCode());
                List<String> ancestorUnits = directoryPort.findAncestorUnitCodes(doc.getUniteEmettriceCode());
                if (ancestorUnits != null) {
                    for (String anc : ancestorUnits) {
                        allowed.add("UNIT:" + anc);
                    }
                }
            }
        } else if (level == ConfidentialityLevel.PUBLIC_INTERNE || level == ConfidentialityLevel.PUBLIC_EXTERNE) {
            allowed.add("__PUBLIC_INTERNE__");
        }

        return new PrincipalSets(Set.copyOf(allowed), Set.copyOf(denied));
    }

    public record PrincipalSets(Set<String> allowed, Set<String> denied) {
    }

    public static boolean isPubliclyExposed(GedDocumentEntity doc, GedDocumentVersionEntity currentVersion) {
        return doc != null
                && doc.getNiveauConfidentialite() == ConfidentialityLevel.PUBLIC_EXTERNE
                && doc.getStatutCycleVie() != null
                && doc.getStatutCycleVie().allowsExternalExposure()
                && doc.getPublicSlug() != null
                && !doc.getPublicSlug().isBlank()
                && doc.getPublieExterneLe() != null
                && currentVersion != null
                && currentVersion.isEstPdfa();
    }

    public static List<String> tokenizeTerms(String queryText) {
        if (queryText == null || queryText.isBlank()) {
            return List.of();
        }
        String[] raw = queryText.trim().split("\\s+");
        List<String> terms = new ArrayList<>();
        for (String part : raw) {
            String cleaned = part.replaceAll("[^\\p{L}\\p{N}_-]", "");
            if (!cleaned.isBlank()) {
                terms.add(cleaned.toLowerCase(Locale.ROOT));
            }
        }
        return terms;
    }

    private static double computeScore(
            GedDocumentEntity doc,
            String textOcr,
            String metadataFlat,
            List<String> terms
    ) {
        if (terms.isEmpty()) {
            return 1.0;
        }
        String chrono = safeLower(doc.getNumeroChrono());
        String titre = safeLower(doc.getTitre());
        String desc = safeLower(doc.getDescription());
        String body = safeLower(textOcr);
        String meta = safeLower(metadataFlat);

        double score = 0.0;
        for (String term : terms) {
            boolean termHit = false;
            if (chrono.contains(term)) {
                score += 5.0;
                termHit = true;
            }
            if (titre.contains(term)) {
                score += 3.0;
                termHit = true;
            }
            if (desc.contains(term) || meta.contains(term)) {
                score += 1.5;
                termHit = true;
            }
            if (body.contains(term)) {
                score += 2.0;
                termHit = true;
            }
            if (!termHit) {
                return 0.0;
            }
        }
        return score;
    }

    public static String buildHighlightSnippet(
            String titre,
            String textOcr,
            String metadataFlat,
            List<String> terms
    ) {
        String source = (textOcr != null && !textOcr.isBlank())
                ? textOcr.replaceAll("\\s+", " ").trim()
                : ((metadataFlat != null && !metadataFlat.isBlank())
                ? metadataFlat.replaceAll("\\s+", " ").trim()
                : (titre != null ? titre.trim() : ""));
        if (source.isEmpty()) {
            return "";
        }
        if (terms == null || terms.isEmpty()) {
            String clip = source.length() > 180 ? source.substring(0, 177) + "..." : source;
            return escapeHtml(clip);
        }

        String lowerSource = source.toLowerCase(Locale.ROOT);
        int matchIdx = -1;
        for (String term : terms) {
            int idx = lowerSource.indexOf(term);
            if (idx >= 0 && (matchIdx < 0 || idx < matchIdx)) {
                matchIdx = idx;
            }
        }

        String window;
        if (matchIdx < 0) {
            String base = titre != null ? titre.trim() : source;
            window = base.length() > 180 ? base.substring(0, 177) + "..." : base;
        } else {
            int start = Math.max(0, matchIdx - SNIPPET_RADIUS);
            int end = Math.min(source.length(), matchIdx + SNIPPET_RADIUS + 40);
            String prefix = start > 0 ? "..." : "";
            String suffix = end < source.length() ? "..." : "";
            window = prefix + source.substring(start, end) + suffix;
        }

        String escaped = escapeHtml(window);
        for (String term : terms) {
            String escapedTerm = escapeHtml(term);
            Pattern p = Pattern.compile(Pattern.quote(escapedTerm), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
            Matcher m = p.matcher(escaped);
            escaped = m.replaceAll(mr -> "<mark>" + Matcher.quoteReplacement(mr.group()) + "</mark>");
        }
        return escaped;
    }

    public static String escapeHtml(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private static String flattenMetadata(Map<String, Object> metadata) {
        if (metadata == null || metadata.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        metadata.forEach((k, v) -> {
            if (v != null) {
                sb.append(k).append(' ').append(v).append(' ');
            }
        });
        return sb.toString();
    }

    private static String safeLower(String raw) {
        return raw == null ? "" : raw.toLowerCase(Locale.ROOT);
    }
}
