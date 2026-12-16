package com.sodepa.erp.ged.core.application;

import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;
import com.sodepa.erp.ged.core.domain.GedAclRight;
import com.sodepa.erp.ged.core.domain.GedAclTargetType;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAclEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentVersionEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDossierEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAclRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentVersionRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDossierRepository;
import com.sodepa.erp.ged.core.infrastructure.search.OpenSearchGedAdapter;
import com.sodepa.erp.ged.core.infrastructure.search.PostgresGedSearchAdapter;
import com.sodepa.erp.ged.core.spi.GedDirectoryPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import com.sodepa.erp.ged.core.spi.GedSearchIndexPort;
import com.sodepa.erp.ged.core.spi.GedSearchIndexPort.GedSearchDocument;
import com.sodepa.erp.ged.core.spi.GedSearchIndexPort.GedSearchHit;
import com.sodepa.erp.ged.core.spi.GedSearchIndexPort.GedSearchQuery;
import com.sodepa.erp.ged.core.spi.GedSearchIndexPort.GedSearchResultPage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Service applicatif d'indexation et de recherche plein texte GED (interne ACL + portail {@code PUBLIC_EXTERNE}).
 * <p>
 * Combine l'indexation moteur ({@link GedSearchIndexPort}) et un post-filtrage systématique
 * défense-en-profondeur via {@link GedAclEvaluator} afin qu'aucune révocation ACL récente
 * ne puisse provoquer de fuite de métadonnées ou d'extraits OCR.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class GedSearchService {

    private final GedSearchIndexPort searchIndexPort;
    private final GedDocumentRepository documentRepository;
    private final GedDocumentVersionRepository versionRepository;
    private final GedAclRepository aclRepository;
    private final GedDossierRepository dossierRepository;
    private final GedDossierService dossierService;
    private final GedAclEvaluator aclEvaluator;
    private final GedDirectoryPort directoryPort;
    private final GedIdentityPort identityPort;
    private final GedAuditChainService auditChainService;
    private final GedProperties properties;

    public record SearchHitItem(
            UUID documentId,
            String numeroChrono,
            String titre,
            String typeDocumentCode,
            ConfidentialityLevel niveauConfidentialite,
            DocumentLifecycleStatus statutCycleVie,
            String statutOcr,
            String highlightSnippet,
            double score,
            Instant dateModification
    ) {
    }

    public record SearchFacets(
            Map<String, Long> byType,
            Map<String, Long> byConfidentiality,
            Map<String, Long> byLifecycleStatus,
            Map<String, Long> byOcrStatus
    ) {
    }

    public record SearchPageResult(
            String provider,
            List<SearchHitItem> hits,
            long totalHits,
            int page,
            int size,
            SearchFacets facets
    ) {
    }

    public record PublicSearchHitItem(
            String publicSlug,
            String numeroChrono,
            String titre,
            String typeDocumentCode,
            String highlightSnippet,
            Instant publieExterneLe
    ) {
    }

    public record PublicSearchPageResult(
            List<PublicSearchHitItem> hits,
            long totalHits,
            int page,
            int size
    ) {
    }

    @Transactional(readOnly = true)
    public SearchPageResult searchInternal(
            String queryText,
            String typeDocumentCode,
            DocumentLifecycleStatus statutCycleVie,
            ConfidentialityLevel confidentialityFilter,
            String statutOcrFilter,
            int page,
            int size
    ) {
        identityPort.requirePermission("VIEW_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, 50));

        Set<String> principals = buildActorPrincipals(actor);
        // Requête large vers le moteur puis post-filtrage ACL défense-en-profondeur + facettes exactes ACL
        GedSearchResultPage raw = searchIndexPort.search(new GedSearchQuery(
                tenantId,
                queryText,
                typeDocumentCode,
                statutCycleVie,
                confidentialityFilter,
                principals,
                false,
                0,
                100
        ));

        Instant now = Instant.now();
        List<SearchHitItem> verifiedAll = new ArrayList<>();
        Map<String, Long> byType = new LinkedHashMap<>();
        Map<String, Long> byConf = new LinkedHashMap<>();
        Map<String, Long> byLifecycle = new LinkedHashMap<>();
        Map<String, Long> byOcr = new LinkedHashMap<>();

        for (GedSearchHit hit : raw.hits()) {
            GedDocumentEntity doc = documentRepository.findByTenantIdAndId(tenantId, hit.documentId()).orElse(null);
            if (doc == null) {
                continue;
            }
            if (confidentialityFilter != null && doc.getNiveauConfidentialite() != confidentialityFilter) {
                continue;
            }
            List<GedDossierEntity> ancestors = dossierService.getAncestorChain(tenantId, doc.getDossier());
            List<GedAclEntity> acls = collectApplicableAcls(doc.getId(), ancestors);
            if (!aclEvaluator.isAllowed(actor, doc, ancestors, acls, GedAclRight.READ, now)) {
                continue;
            }

            GedDocumentVersionEntity ver = doc.getVersionCouranteId() != null
                    ? versionRepository.findByDocumentIdAndId(doc.getId(), doc.getVersionCouranteId()).orElse(null)
                    : null;
            String ocrStatus = ver != null ? ver.getStatutOcr() : "NON_REQUIS";
            if (statutOcrFilter != null && !statutOcrFilter.isBlank()
                    && !statutOcrFilter.trim().equalsIgnoreCase(ocrStatus)) {
                continue;
            }

            String safeType = doc.getTypeDocument() != null ? doc.getTypeDocument().getCode() : "INCONNU";
            String safeConf = doc.getNiveauConfidentialite().name();
            String safeLifecycle = doc.getStatutCycleVie().name();

            byType.merge(safeType, 1L, Long::sum);
            byConf.merge(safeConf, 1L, Long::sum);
            byLifecycle.merge(safeLifecycle, 1L, Long::sum);
            byOcr.merge(ocrStatus, 1L, Long::sum);

            verifiedAll.add(new SearchHitItem(
                    doc.getId(),
                    doc.getNumeroChrono(),
                    doc.getTitre(),
                    safeType,
                    doc.getNiveauConfidentialite(),
                    doc.getStatutCycleVie(),
                    ocrStatus,
                    hit.highlightSnippet(),
                    hit.score(),
                    doc.getModifieLe() != null ? doc.getModifieLe() : doc.getCreeLe()
            ));
        }

        long total = verifiedAll.size();
        int from = Math.min(safePage * safeSize, verifiedAll.size());
        int to = Math.min(from + safeSize, verifiedAll.size());
        List<SearchHitItem> paged = verifiedAll.subList(from, to);

        String effectiveProvider = (searchIndexPort instanceof PostgresGedSearchAdapter)
                || (searchIndexPort instanceof OpenSearchGedAdapter osa && !osa.isRemoteConfigured())
                ? "POSTGRES_FALLBACK"
                : properties.getSearch().getProvider().name();

        return new SearchPageResult(
                effectiveProvider,
                paged,
                total,
                safePage,
                safeSize,
                new SearchFacets(byType, byConf, byLifecycle, byOcr)
        );
    }

    @Transactional(readOnly = true)
    public PublicSearchPageResult searchPublic(
            String queryText,
            String typeDocumentCode,
            int page,
            int size
    ) {
        if (!properties.getPublicPortal().isEnabled()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Portail public désactivé.");
        }
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, 50));
        String defaultTenant = properties.getMultiTenant().getDefaultTenantId();

        GedSearchResultPage raw = searchIndexPort.search(new GedSearchQuery(
                defaultTenant,
                queryText,
                typeDocumentCode,
                null,
                ConfidentialityLevel.PUBLIC_EXTERNE,
                Set.of(),
                true,
                0,
                100
        ));

        List<PublicSearchHitItem> verified = new ArrayList<>();
        for (GedSearchHit hit : raw.hits()) {
            GedDocumentEntity doc = documentRepository.findByTenantIdAndId(defaultTenant, hit.documentId()).orElse(null);
            if (doc == null) {
                continue;
            }
            GedDocumentVersionEntity ver = doc.getVersionCouranteId() != null
                    ? versionRepository.findByDocumentIdAndId(doc.getId(), doc.getVersionCouranteId()).orElse(null)
                    : null;
            if (!PostgresGedSearchAdapter.isPubliclyExposed(doc, ver)) {
                continue;
            }
            verified.add(new PublicSearchHitItem(
                    doc.getPublicSlug(),
                    doc.getNumeroChrono(),
                    doc.getTitre(),
                    doc.getTypeDocument() != null ? doc.getTypeDocument().getCode() : "INCONNU",
                    hit.highlightSnippet(),
                    doc.getPublieExterneLe()
            ));
        }

        long total = verified.size();
        int from = Math.min(safePage * safeSize, verified.size());
        int to = Math.min(from + safeSize, verified.size());
        return new PublicSearchPageResult(verified.subList(from, to), total, safePage, safeSize);
    }

    @Transactional(readOnly = true)
    public void indexDocumentById(UUID documentId) {
        if (documentId == null) {
            return;
        }
        GedDocumentEntity doc = documentRepository.findById(documentId).orElse(null);
        if (doc == null) {
            searchIndexPort.deleteDocument(documentId);
            return;
        }
        if (doc.getStatutCycleVie() == DocumentLifecycleStatus.DETRUIT) {
            searchIndexPort.deleteDocument(documentId);
            return;
        }
        GedSearchDocument searchDoc = toSearchDocument(doc, Instant.now());
        searchIndexPort.indexDocument(searchDoc);
    }

    public void deleteDocumentFromIndex(UUID documentId) {
        if (documentId != null) {
            searchIndexPort.deleteDocument(documentId);
        }
    }

    @Transactional(readOnly = true)
    public int reindexFolderSubtree(String tenantId, UUID dossierId) {
        if (dossierId == null) {
            return 0;
        }
        String safeTenant = (tenantId != null && !tenantId.isBlank())
                ? tenantId
                : properties.getMultiTenant().getDefaultTenantId();
        GedDossierEntity root = dossierRepository.findByTenantIdAndId(safeTenant, dossierId).orElse(null);
        if (root == null) {
            return 0;
        }
        List<GedDossierEntity> subtree = dossierRepository
                .findByTenantIdAndMaterializedPathStartingWithOrderByMaterializedPathAsc(safeTenant, root.getMaterializedPath());
        List<UUID> dossierIds = subtree.stream().map(GedDossierEntity::getId).toList();
        if (dossierIds.isEmpty()) {
            return 0;
        }
        List<GedDocumentEntity> impacted = documentRepository.findByTenantIdAndDossierIdIn(safeTenant, dossierIds);
        Instant now = Instant.now();
        int count = 0;
        for (GedDocumentEntity doc : impacted) {
            if (doc.getStatutCycleVie() != DocumentLifecycleStatus.DETRUIT) {
                searchIndexPort.indexDocument(toSearchDocument(doc, now));
                count++;
            }
        }
        return count;
    }

    @Transactional
    public int reindexTenant(String clientIp) {
        identityPort.requirePermission("ADMIN_GED_TYPES");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);

        List<GedDocumentEntity> docs = documentRepository.findByTenantId(tenantId);
        Instant now = Instant.now();
        int indexed = 0;
        for (GedDocumentEntity doc : docs) {
            if (doc.getStatutCycleVie() == DocumentLifecycleStatus.DETRUIT) {
                searchIndexPort.deleteDocument(doc.getId());
            } else {
                searchIndexPort.indexDocument(toSearchDocument(doc, now));
                indexed++;
            }
        }

        auditChainService.record(
                tenantId,
                null,
                null,
                "GED_SEARCH_REINDEX_EXECUTED",
                actor.userId(),
                actor.username(),
                actor.unitCodes().isEmpty() ? null : actor.unitCodes().iterator().next(),
                ConfidentialityLevel.CONFIDENTIEL,
                null,
                false,
                true,
                clientIp,
                Map.of("indexedCount", indexed)
        );
        return indexed;
    }

    public GedSearchDocument toSearchDocument(GedDocumentEntity doc, Instant now) {
        List<GedDossierEntity> ancestors = dossierService.getAncestorChain(doc.getTenantId(), doc.getDossier());
        List<GedAclEntity> allAcls = collectApplicableAcls(doc.getId(), ancestors);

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

        GedDocumentVersionEntity ver = doc.getVersionCouranteId() != null
                ? versionRepository.findByDocumentIdAndId(doc.getId(), doc.getVersionCouranteId()).orElse(null)
                : null;
        String texteOcr = ver != null && ver.getTexteExtrait() != null
                ? ver.getTexteExtrait()
                : (ver != null && ver.getTexteExtraitRef() != null ? ver.getTexteExtraitRef() : "");
        boolean publiclyExposed = PostgresGedSearchAdapter.isPubliclyExposed(doc, ver);

        return new GedSearchDocument(
                doc.getId(),
                doc.getTenantId(),
                doc.getNumeroChrono(),
                doc.getTitre(),
                doc.getTypeDocument() != null ? doc.getTypeDocument().getCode() : "INCONNU",
                doc.getStatutCycleVie(),
                doc.getNiveauConfidentialite(),
                doc.getUniteEmettriceCode(),
                doc.getAuteurId(),
                texteOcr,
                doc.getMetadonnees() != null ? new HashMap<>(doc.getMetadonnees()) : Map.of(),
                Set.copyOf(allowed),
                Set.copyOf(denied),
                publiclyExposed,
                doc.getModifieLe() != null ? doc.getModifieLe() : doc.getCreeLe()
        );
    }

    private List<GedAclEntity> collectApplicableAcls(UUID documentId, List<GedDossierEntity> ancestors) {
        List<GedAclEntity> combined = new ArrayList<>(
                aclRepository.findByCibleTypeAndCibleId(GedAclTargetType.DOCUMENT, documentId));
        if (ancestors != null && !ancestors.isEmpty()) {
            List<UUID> folderIds = ancestors.stream().map(GedDossierEntity::getId).toList();
            combined.addAll(aclRepository.findByCibleTypeAndCibleIdIn(GedAclTargetType.DOSSIER, folderIds));
        }
        return combined;
    }

    private static Set<String> buildActorPrincipals(GedActor actor) {
        Set<String> principals = new HashSet<>();
        principals.add("__PUBLIC_INTERNE__");
        if (actor.userId() != null && !actor.userId().isBlank()) {
            principals.add("USER:" + actor.userId());
        }
        for (String unit : actor.unitCodes()) {
            principals.add("UNIT:" + unit);
        }
        for (String poste : actor.posteCodes()) {
            principals.add("POSTE:" + poste);
        }
        return principals;
    }

    private String resolveTenant(GedActor actor) {
        return (!properties.getMultiTenant().isEnabled() || actor.tenantId() == null || actor.tenantId().isBlank())
                ? properties.getMultiTenant().getDefaultTenantId()
                : actor.tenantId();
    }
}
