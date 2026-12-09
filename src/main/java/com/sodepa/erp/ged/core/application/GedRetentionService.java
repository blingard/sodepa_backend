package com.sodepa.erp.ged.core.application;

import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;
import com.sodepa.erp.ged.core.domain.DocumentRetentionDisposition;
import com.sodepa.erp.ged.core.domain.GedAccessDeniedException;
import com.sodepa.erp.ged.core.domain.GedAclRight;
import com.sodepa.erp.ged.core.domain.GedEliminationStatus;
import com.sodepa.erp.ged.core.domain.GedPipelineEvents.GedDocumentIndexEvent;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.infrastructure.entities.GedBordereauEliminationEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedBordereauEliminationItemEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentVersionEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedTypeDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedBordereauEliminationItemRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedBordereauEliminationRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentVersionRepository;
import com.sodepa.erp.ged.core.spi.GedAuditAnalyticsPort;
import com.sodepa.erp.ged.core.spi.GedAuditAnalyticsPort.GedMakerCheckerEvent;
import com.sodepa.erp.ged.core.spi.GedBinaryStoragePort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Service SAE (Système d'Archivage Électronique) gérant l'expiration des DUA, le gel juridique
 * {@code Legal Hold} WORM, la préparation et la validation stricte Maker-Checker des bordereaux
 * d'élimination avant purge physique dans MinIO et traçabilité dans ClickHouse.
 */
@Service
@Slf4j
public class GedRetentionService {

    private static final Set<DocumentLifecycleStatus> DUA_TRANSITION_ELIGIBLE_STATUTS = Set.of(
            DocumentLifecycleStatus.VALIDE_PUBLIE,
            DocumentLifecycleStatus.ARCHIVE_PROBANT,
            DocumentLifecycleStatus.OBSOLETE
    );

    private final GedDocumentRepository documentRepository;
    private final GedDocumentVersionRepository versionRepository;
    private final GedBordereauEliminationRepository bordereauRepository;
    private final GedBordereauEliminationItemRepository itemRepository;
    private final GedBinaryStoragePort storagePort;
    private final GedIdentityPort identityPort;
    private final GedDocumentCoreService documentCoreService;
    private final GedAuditChainService auditChainService;
    private final GedAuditAnalyticsPort analyticsPort;
    private final GedEliminationPdfService pdfService;
    private final GedProperties properties;
    private final ApplicationEventPublisher eventPublisher;

    @Autowired
    public GedRetentionService(
            GedDocumentRepository documentRepository,
            GedDocumentVersionRepository versionRepository,
            GedBordereauEliminationRepository bordereauRepository,
            GedBordereauEliminationItemRepository itemRepository,
            GedBinaryStoragePort storagePort,
            GedIdentityPort identityPort,
            GedDocumentCoreService documentCoreService,
            GedAuditChainService auditChainService,
            GedAuditAnalyticsPort analyticsPort,
            GedEliminationPdfService pdfService,
            GedProperties properties,
            @Autowired(required = false) ApplicationEventPublisher eventPublisher
    ) {
        this.documentRepository = documentRepository;
        this.versionRepository = versionRepository;
        this.bordereauRepository = bordereauRepository;
        this.itemRepository = itemRepository;
        this.storagePort = storagePort;
        this.identityPort = identityPort;
        this.documentCoreService = documentCoreService;
        this.auditChainService = auditChainService;
        this.analyticsPort = analyticsPort;
        this.pdfService = pdfService;
        this.properties = properties;
        this.eventPublisher = eventPublisher;
    }

    public GedRetentionService(
            GedDocumentRepository documentRepository,
            GedDocumentVersionRepository versionRepository,
            GedBordereauEliminationRepository bordereauRepository,
            GedBordereauEliminationItemRepository itemRepository,
            GedBinaryStoragePort storagePort,
            GedIdentityPort identityPort,
            GedDocumentCoreService documentCoreService,
            GedAuditChainService auditChainService,
            GedAuditAnalyticsPort analyticsPort,
            GedEliminationPdfService pdfService,
            GedProperties properties
    ) {
        this(documentRepository, versionRepository, bordereauRepository, itemRepository,
                storagePort, identityPort, documentCoreService, auditChainService,
                analyticsPort, pdfService, properties, null);
    }

    public record SaeEligibleDocumentItem(
            UUID documentId,
            String numeroChrono,
            String titre,
            String typeDocumentCode,
            String sortFinal,
            DocumentLifecycleStatus statutCycleVie,
            ConfidentialityLevel niveauConfidentialite,
            LocalDate dateFinDua,
            boolean legalHold,
            String legalHoldMotif,
            String legalHoldPar,
            Instant legalHoldLe,
            boolean duaExpiree,
            boolean eliminable
    ) {
    }

    public record EliminationBordereauSummary(
            UUID id,
            String numeroBordereau,
            String motif,
            GedEliminationStatus statut,
            String makerId,
            String makerNom,
            String checkerId,
            String checkerNom,
            String motifDecisionChecker,
            String bordereauPdfSha256,
            int nbDocuments,
            int nbVersionsPurgees,
            long tailleTotaleOctets,
            Instant creeLe,
            Instant decideLe
    ) {
        public static EliminationBordereauSummary from(GedBordereauEliminationEntity e) {
            return new EliminationBordereauSummary(
                    e.getId(), e.getNumeroBordereau(), e.getMotif(), e.getStatut(),
                    e.getMakerId(), e.getMakerNom(), e.getCheckerId(), e.getCheckerNom(),
                    e.getMotifDecisionChecker(), e.getBordereauPdfSha256(),
                    e.getNbDocuments(), e.getNbVersionsPurgees(), e.getTailleTotaleOctets(),
                    e.getCreeLe(), e.getDecideLe()
            );
        }
    }

    public record EliminationItemSummary(
            UUID id,
            UUID documentId,
            String numeroChrono,
            String titre,
            String typeDocumentCode,
            LocalDate dateFinDua,
            String sortFinal,
            int nbVersions,
            long tailleOctets,
            String sha256DerniereVersion,
            boolean purgeEffectuee,
            Instant purgeLe
    ) {
        public static EliminationItemSummary from(GedBordereauEliminationItemEntity i) {
            return new EliminationItemSummary(
                    i.getId(), i.getDocumentId(), i.getNumeroChrono(), i.getTitre(),
                    i.getTypeDocumentCode(), i.getDateFinDua(), i.getSortFinal(),
                    i.getNbVersions(), i.getTailleOctets(), i.getSha256DerniereVersion(),
                    i.isPurgeEffectuee(), i.getPurgeLe()
            );
        }
    }

    public record EliminationBordereauDetail(
            EliminationBordereauSummary bordereau,
            List<EliminationItemSummary> items
    ) {
    }

    @Scheduled(cron = "${ged.retention.dua-check-cron:0 30 1 * * *}")
    @SchedulerLock(name = "gedDuaEligibilityDaily", lockAtMostFor = "PT10M", lockAtLeastFor = "PT15S")
    @Transactional
    public void runDailyDuaCheck() {
        int marked = evaluateDuaEligibilityInternal(LocalDate.now(), "SYSTEM_SAE", null);
        if (marked > 0) {
            log.info("[GED-SAE] {} document(s) passés en statut ELIMINABLE à l'expiration DUA.", marked);
        }
    }

    @Transactional
    public int evaluateDuaEligibility(LocalDate referenceDate, String clientIp) {
        identityPort.requirePermission("DELETE_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        LocalDate safeRef = referenceDate != null ? referenceDate : LocalDate.now();
        return evaluateDuaEligibilityInternal(safeRef, actor.userId(), clientIp);
    }

    @Transactional(readOnly = true)
    public List<SaeEligibleDocumentItem> listEligibleDocuments(LocalDate referenceDate) {
        identityPort.requirePermission("VIEW_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = documentCoreService.resolveTenantForActor(actor);
        LocalDate ref = referenceDate != null ? referenceDate : LocalDate.now();
        LocalDate horizon = ref.plusDays(90);

        List<GedDocumentEntity> allDocs = documentRepository.findByTenantId(tenantId);
        List<SaeEligibleDocumentItem> results = new ArrayList<>();
        for (GedDocumentEntity doc : allDocs) {
            if (!documentCoreService.hasDocumentRight(actor, doc, GedAclRight.READ)) {
                continue;
            }
            boolean relevant = doc.isLegalHold()
                    || doc.getStatutCycleVie() == DocumentLifecycleStatus.ELIMINABLE
                    || doc.getStatutCycleVie() == DocumentLifecycleStatus.DETRUIT
                    || (doc.getDateFinDua() != null && !doc.getDateFinDua().isAfter(horizon));
            if (!relevant) {
                continue;
            }
            GedTypeDocumentEntity type = doc.getTypeDocument();
            DocumentRetentionDisposition sort = type != null && type.getSortFinal() != null
                    ? type.getSortFinal()
                    : DocumentRetentionDisposition.CONSERVATION_DEFINITIVE;
            boolean duaExpiree = doc.getDateFinDua() != null && !doc.getDateFinDua().isAfter(ref);
            boolean eliminable = doc.getStatutCycleVie() == DocumentLifecycleStatus.ELIMINABLE
                    && !doc.isLegalHold()
                    && duaExpiree
                    && sort != DocumentRetentionDisposition.CONSERVATION_DEFINITIVE;

            results.add(new SaeEligibleDocumentItem(
                    doc.getId(),
                    doc.getNumeroChrono(),
                    doc.getTitre(),
                    type != null ? type.getCode() : "INCONNU",
                    sort.name(),
                    doc.getStatutCycleVie(),
                    doc.getNiveauConfidentialite(),
                    doc.getDateFinDua(),
                    doc.isLegalHold(),
                    doc.getLegalHoldMotif(),
                    doc.getLegalHoldPar(),
                    doc.getLegalHoldLe(),
                    duaExpiree,
                    eliminable
            ));
        }

        results.sort(Comparator.comparing(SaeEligibleDocumentItem::dateFinDua,
                Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(SaeEligibleDocumentItem::numeroChrono));
        return results;
    }

    @Transactional
    public SaeEligibleDocumentItem setLegalHold(UUID documentId, boolean enabled, String motif, String clientIp) {
        identityPort.requirePermission("DELETE_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = documentCoreService.resolveTenantForActor(actor);

        if (motif == null || motif.trim().length() < 5) {
            throw new GedValidationException("Un motif d'au moins 5 caractères est obligatoire pour le Legal Hold.");
        }
        GedDocumentEntity doc = documentRepository.findByTenantIdAndId(tenantId, documentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document GED introuvable."));
        documentCoreService.enforceDocumentRight(actor, doc, GedAclRight.READ, "SAE_LEGAL_HOLD_DENIED", clientIp);

        if (doc.getStatutCycleVie() == DocumentLifecycleStatus.DETRUIT) {
            throw new GedValidationException("Impossible de modifier le Legal Hold d'un document déjà détruit.");
        }

        List<GedDocumentVersionEntity> versions =
                versionRepository.findByDocumentIdOrderByNumeroMajeurDescNumeroMineurDesc(doc.getId());
        boolean hasWormVersion = false;
        for (GedDocumentVersionEntity ver : versions) {
            if (ver.isEstWormVerrouille()) {
                hasWormVersion = true;
                storagePort.setLegalHold(ver.getBucketS3(), ver.getS3ObjectKey(), ver.getS3VersionId(), enabled);
            }
        }

        Instant now = Instant.now();
        doc.setLegalHold(enabled);
        doc.setLegalHoldMotif(motif.trim());
        doc.setLegalHoldPar(actor.userId());
        doc.setLegalHoldLe(now);
        if (enabled && doc.getStatutCycleVie() == DocumentLifecycleStatus.ELIMINABLE) {
            doc.setStatutCycleVie(hasWormVersion
                    ? DocumentLifecycleStatus.ARCHIVE_PROBANT
                    : DocumentLifecycleStatus.VALIDE_PUBLIE);
        }
        doc.setModifieLe(now);
        GedDocumentEntity saved = documentRepository.save(doc);

        auditChainService.record(
                tenantId,
                saved.getId(),
                saved.getVersionCouranteId(),
                enabled ? "DOCUMENT_LEGAL_HOLD_ENABLED" : "DOCUMENT_LEGAL_HOLD_RELEASED",
                actor.userId(),
                actor.username(),
                saved.getUniteEmettriceCode(),
                saved.getNiveauConfidentialite(),
                saved.getStatutCycleVie(),
                false,
                true,
                clientIp,
                Map.of("motif", motif.trim(), "hasWormVersion", hasWormVersion)
        );
        publishIndexEvent(saved.getId(), saved.getVersionCouranteId(), tenantId, false);

        GedTypeDocumentEntity type = saved.getTypeDocument();
        DocumentRetentionDisposition sort = type != null && type.getSortFinal() != null
                ? type.getSortFinal()
                : DocumentRetentionDisposition.CONSERVATION_DEFINITIVE;
        LocalDate today = LocalDate.now();
        boolean duaExpiree = saved.getDateFinDua() != null && !saved.getDateFinDua().isAfter(today);
        boolean eliminable = saved.getStatutCycleVie() == DocumentLifecycleStatus.ELIMINABLE
                && !saved.isLegalHold()
                && duaExpiree
                && sort != DocumentRetentionDisposition.CONSERVATION_DEFINITIVE;

        return new SaeEligibleDocumentItem(
                saved.getId(),
                saved.getNumeroChrono(),
                saved.getTitre(),
                type != null ? type.getCode() : "INCONNU",
                sort.name(),
                saved.getStatutCycleVie(),
                saved.getNiveauConfidentialite(),
                saved.getDateFinDua(),
                saved.isLegalHold(),
                saved.getLegalHoldMotif(),
                saved.getLegalHoldPar(),
                saved.getLegalHoldLe(),
                duaExpiree,
                eliminable
        );
    }

    @Transactional
    public EliminationBordereauDetail proposerElimination(
            List<UUID> documentIds,
            String motif,
            String clientIp
    ) {
        identityPort.requirePermission("DELETE_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = documentCoreService.resolveTenantForActor(actor);

        if (documentIds == null || documentIds.isEmpty()) {
            throw new GedValidationException("Sélectionnez au moins un document éligible pour le bordereau d'élimination.");
        }
        if (documentIds.size() > 100) {
            throw new GedValidationException("Un bordereau d'élimination est limité à 100 documents.");
        }
        if (motif == null || motif.trim().length() < 5) {
            throw new GedValidationException("Un motif d'élimination d'au moins 5 caractères est obligatoire.");
        }

        List<UUID> uniqueIds = documentIds.stream().distinct().toList();
        if (itemRepository.existsAnyDocumentInBordereauWithStatus(uniqueIds, GedEliminationStatus.PROPOSE)) {
            throw new GedValidationException("Un ou plusieurs documents figurent déjà dans un bordereau PROPOSE.");
        }

        LocalDate today = LocalDate.now();
        List<GedBordereauEliminationItemEntity> pendingItems = new ArrayList<>();
        long totalBytes = 0L;
        UUID bordereauId = UUID.randomUUID();

        for (UUID docId : uniqueIds) {
            GedDocumentEntity doc = documentRepository.findByTenantIdAndId(tenantId, docId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document GED introuvable : " + docId));
            documentCoreService.enforceDocumentRight(actor, doc, GedAclRight.READ, "SAE_ELIMINATION_PROPOSE_DENIED", clientIp);
            validateDocumentEligibleForElimination(doc, today);

            List<GedDocumentVersionEntity> versions =
                    versionRepository.findByDocumentIdOrderByNumeroMajeurDescNumeroMineurDesc(doc.getId());
            long docBytes = versions.stream().mapToLong(v -> Math.max(0L, v.getTailleOctets())).sum();
            String lastSha = versions.isEmpty() ? null : versions.get(0).getSha256Hash();
            totalBytes += docBytes;

            GedTypeDocumentEntity type = doc.getTypeDocument();
            pendingItems.add(GedBordereauEliminationItemEntity.builder()
                    .id(UUID.randomUUID())
                    .bordereauId(bordereauId)
                    .documentId(doc.getId())
                    .numeroChrono(doc.getNumeroChrono())
                    .titre(doc.getTitre())
                    .typeDocumentCode(type != null ? type.getCode() : "INCONNU")
                    .dateFinDua(doc.getDateFinDua())
                    .sortFinal(type != null && type.getSortFinal() != null
                            ? type.getSortFinal().name()
                            : DocumentRetentionDisposition.CONSERVATION_DEFINITIVE.name())
                    .nbVersions(versions.size())
                    .tailleOctets(docBytes)
                    .sha256DerniereVersion(lastSha)
                    .purgeEffectuee(false)
                    .build());
        }

        String numero = nextBordereauNumber(tenantId, today);
        Instant now = Instant.now();
        GedBordereauEliminationEntity bordereau = GedBordereauEliminationEntity.builder()
                .id(bordereauId)
                .tenantId(tenantId)
                .numeroBordereau(numero)
                .motif(motif.trim())
                .statut(GedEliminationStatus.PROPOSE)
                .makerId(actor.userId())
                .makerNom(actor.displayName())
                .nbDocuments(pendingItems.size())
                .nbVersionsPurgees(0)
                .tailleTotaleOctets(totalBytes)
                .creeLe(now)
                .build();

        GedBordereauEliminationEntity savedBordereau = bordereauRepository.save(bordereau);
        for (GedBordereauEliminationItemEntity item : pendingItems) {
            itemRepository.save(item);
        }

        auditChainService.record(
                tenantId,
                null,
                null,
                "SAE_ELIMINATION_PROPOSED",
                actor.userId(),
                actor.username(),
                actor.unitCodes().isEmpty() ? null : actor.unitCodes().iterator().next(),
                ConfidentialityLevel.CONFIDENTIEL,
                DocumentLifecycleStatus.ELIMINABLE,
                false,
                true,
                clientIp,
                Map.of(
                        "bordereauId", savedBordereau.getId().toString(),
                        "numeroBordereau", savedBordereau.getNumeroBordereau(),
                        "nbDocuments", savedBordereau.getNbDocuments()
                )
        );
        emitMakerChecker(savedBordereau, "PROPOSED", now);

        return new EliminationBordereauDetail(
                EliminationBordereauSummary.from(savedBordereau),
                pendingItems.stream().map(EliminationItemSummary::from).toList()
        );
    }

    @Transactional
    public EliminationBordereauDetail deciderElimination(
            UUID bordereauId,
            boolean approuver,
            String motifDecision,
            String clientIp
    ) {
        identityPort.requirePermission("DELETE_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = documentCoreService.resolveTenantForActor(actor);

        GedBordereauEliminationEntity bordereau = bordereauRepository.findByTenantIdAndId(tenantId, bordereauId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Bordereau d'élimination introuvable."));

        if (bordereau.getStatut() != GedEliminationStatus.PROPOSE) {
            throw new GedValidationException("Ce bordereau a déjà été décidé (" + bordereau.getStatut() + ").");
        }

        if (actor.userId().trim().equalsIgnoreCase(bordereau.getMakerId().trim())) {
            auditChainService.record(
                    tenantId,
                    null,
                    null,
                    "SAE_ELIMINATION_SELF_APPROVAL_DENIED",
                    actor.userId(),
                    actor.username(),
                    null,
                    ConfidentialityLevel.CONFIDENTIEL,
                    null,
                    false,
                    false,
                    clientIp,
                    Map.of("bordereauId", bordereau.getId().toString(), "makerId", bordereau.getMakerId())
            );
            throw new GedAccessDeniedException(
                    "Contrôle Maker-Checker : l'initiateur du bordereau d'élimination ne peut ni l'approuver ni le décider.");
        }

        List<GedBordereauEliminationItemEntity> items = itemRepository.findByBordereauIdOrderByNumeroChronoAsc(bordereau.getId());
        Instant now = Instant.now();

        if (!approuver) {
            if (motifDecision == null || motifDecision.trim().length() < 5) {
                throw new GedValidationException("Un motif d'au moins 5 caractères est obligatoire pour rejeter un bordereau.");
            }
            bordereau.setStatut(GedEliminationStatus.REJETE);
            bordereau.setCheckerId(actor.userId());
            bordereau.setCheckerNom(actor.displayName());
            bordereau.setMotifDecisionChecker(motifDecision.trim());
            bordereau.setDecideLe(now);
            GedBordereauEliminationEntity rejected = bordereauRepository.save(bordereau);

            auditChainService.record(
                    tenantId,
                    null,
                    null,
                    "SAE_ELIMINATION_REJECTED",
                    actor.userId(),
                    actor.username(),
                    actor.unitCodes().isEmpty() ? null : actor.unitCodes().iterator().next(),
                    ConfidentialityLevel.CONFIDENTIEL,
                    null,
                    false,
                    true,
                    clientIp,
                    Map.of("bordereauId", rejected.getId().toString(), "motif", motifDecision.trim())
            );
            emitMakerChecker(rejected, "REJECTED", now);
            return new EliminationBordereauDetail(
                    EliminationBordereauSummary.from(rejected),
                    items.stream().map(EliminationItemSummary::from).toList()
            );
        }

        // Validation atomique préalable de chaque document avant toute suppression MinIO
        LocalDate today = LocalDate.now();
        List<GedDocumentEntity> docsToPurge = new ArrayList<>();
        for (GedBordereauEliminationItemEntity item : items) {
            GedDocumentEntity doc = documentRepository.findByTenantIdAndId(tenantId, item.getDocumentId())
                    .orElseThrow(() -> new GedValidationException(
                            "Document introuvable pour élimination : " + item.getNumeroChrono()));
            validateDocumentEligibleForElimination(doc, today);
            docsToPurge.add(doc);
        }

        int purgedVersions = 0;
        for (int i = 0; i < items.size(); i++) {
            GedBordereauEliminationItemEntity item = items.get(i);
            GedDocumentEntity doc = docsToPurge.get(i);

            List<GedDocumentVersionEntity> versions =
                    versionRepository.findByDocumentIdOrderByNumeroMajeurDescNumeroMineurDesc(doc.getId());
            for (GedDocumentVersionEntity ver : versions) {
                storagePort.deleteObjectIfUnlocked(ver.getBucketS3(), ver.getS3ObjectKey(), ver.getS3VersionId());
                ver.setTexteExtrait(null);
                ver.setTexteExtraitRef(null);
                versionRepository.save(ver);
                purgedVersions++;
            }

            doc.setStatutCycleVie(DocumentLifecycleStatus.DETRUIT);
            doc.setDetruitLe(now);
            doc.setPublicSlug(null);
            doc.setPublieExterneLe(null);
            doc.setModifieLe(now);
            documentRepository.save(doc);

            item.setPurgeEffectuee(true);
            item.setPurgeLe(now);
            itemRepository.save(item);

            auditChainService.record(
                    tenantId,
                    doc.getId(),
                    doc.getVersionCouranteId(),
                    "DOCUMENT_PHYSICALLY_DESTROYED",
                    actor.userId(),
                    actor.username(),
                    doc.getUniteEmettriceCode(),
                    doc.getNiveauConfidentialite(),
                    DocumentLifecycleStatus.DETRUIT,
                    false,
                    true,
                    clientIp,
                    Map.of(
                            "bordereauId", bordereau.getId().toString(),
                            "numeroBordereau", bordereau.getNumeroBordereau(),
                            "versionsPurged", versions.size()
                    )
            );
            publishDeleteIndexEvent(doc.getId(), tenantId);
        }

        bordereau.setStatut(GedEliminationStatus.APPROUVE_EXECUTE);
        bordereau.setCheckerId(actor.userId());
        bordereau.setCheckerNom(actor.displayName());
        bordereau.setMotifDecisionChecker(motifDecision != null && !motifDecision.isBlank()
                ? motifDecision.trim()
                : "Approuvé et purgé physiquement par contrôle Checker SAE.");
        bordereau.setNbVersionsPurgees(purgedVersions);
        bordereau.setDecideLe(now);

        byte[] pdfBytes = pdfService.generateBordereauPdf(bordereau, items);
        bordereau.setBordereauPdfSha256(sha256Hex(pdfBytes));
        GedBordereauEliminationEntity executed = bordereauRepository.save(bordereau);

        auditChainService.record(
                tenantId,
                null,
                null,
                "SAE_ELIMINATION_APPROVED_EXECUTED",
                actor.userId(),
                actor.username(),
                actor.unitCodes().isEmpty() ? null : actor.unitCodes().iterator().next(),
                ConfidentialityLevel.CONFIDENTIEL,
                DocumentLifecycleStatus.DETRUIT,
                false,
                true,
                clientIp,
                Map.of(
                        "bordereauId", executed.getId().toString(),
                        "numeroBordereau", executed.getNumeroBordereau(),
                        "nbVersionsPurgees", purgedVersions,
                        "pdfSha256", executed.getBordereauPdfSha256()
                )
        );
        emitMakerChecker(executed, "APPROVED_EXECUTED", now);

        return new EliminationBordereauDetail(
                EliminationBordereauSummary.from(executed),
                items.stream().map(EliminationItemSummary::from).toList()
        );
    }

    @Transactional(readOnly = true)
    public List<EliminationBordereauSummary> listBordereaux() {
        identityPort.requirePermission("VIEW_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = documentCoreService.resolveTenantForActor(actor);
        return bordereauRepository.findByTenantIdOrderByCreeLeDesc(tenantId).stream()
                .map(EliminationBordereauSummary::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public EliminationBordereauDetail getBordereauDetail(UUID bordereauId) {
        identityPort.requirePermission("VIEW_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = documentCoreService.resolveTenantForActor(actor);

        GedBordereauEliminationEntity bordereau = bordereauRepository.findByTenantIdAndId(tenantId, bordereauId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Bordereau d'élimination introuvable."));
        List<EliminationItemSummary> items = itemRepository.findByBordereauIdOrderByNumeroChronoAsc(bordereau.getId())
                .stream()
                .map(EliminationItemSummary::from)
                .toList();
        return new EliminationBordereauDetail(EliminationBordereauSummary.from(bordereau), items);
    }

    @Transactional(readOnly = true)
    public byte[] generateBordereauPdf(UUID bordereauId) {
        identityPort.requirePermission("VIEW_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = documentCoreService.resolveTenantForActor(actor);

        GedBordereauEliminationEntity bordereau = bordereauRepository.findByTenantIdAndId(tenantId, bordereauId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Bordereau d'élimination introuvable."));
        List<GedBordereauEliminationItemEntity> items =
                itemRepository.findByBordereauIdOrderByNumeroChronoAsc(bordereau.getId());
        return pdfService.generateBordereauPdf(bordereau, items);
    }

    private int evaluateDuaEligibilityInternal(LocalDate referenceDate, String actorId, String clientIp) {
        List<GedDocumentEntity> candidates = documentRepository
                .findByLegalHoldFalseAndStatutCycleVieInAndDateFinDuaLessThanEqual(
                        DUA_TRANSITION_ELIGIBLE_STATUTS, referenceDate);
        int marked = 0;
        Instant now = Instant.now();
        for (GedDocumentEntity doc : candidates) {
            if (doc.getTypeDocument() != null
                    && doc.getTypeDocument().getSortFinal() == DocumentRetentionDisposition.CONSERVATION_DEFINITIVE) {
                continue;
            }
            doc.setStatutCycleVie(DocumentLifecycleStatus.ELIMINABLE);
            doc.setModifieLe(now);
            GedDocumentEntity saved = documentRepository.save(doc);

            auditChainService.record(
                    saved.getTenantId(),
                    saved.getId(),
                    saved.getVersionCouranteId(),
                    "DOCUMENT_MARKED_ELIMINABLE",
                    actorId,
                    actorId,
                    saved.getUniteEmettriceCode(),
                    saved.getNiveauConfidentialite(),
                    DocumentLifecycleStatus.ELIMINABLE,
                    false,
                    true,
                    clientIp,
                    Map.of("dateFinDua", String.valueOf(saved.getDateFinDua()), "referenceDate", referenceDate.toString())
            );
            publishIndexEvent(saved.getId(), saved.getVersionCouranteId(), saved.getTenantId(), false);
            marked++;
        }
        return marked;
    }

    private static void validateDocumentEligibleForElimination(GedDocumentEntity doc, LocalDate today) {
        if (doc.getStatutCycleVie() != DocumentLifecycleStatus.ELIMINABLE) {
            throw new GedValidationException(
                    "Le document " + doc.getNumeroChrono() + " n'est pas en statut ELIMINABLE.");
        }
        if (doc.isLegalHold()) {
            throw new GedValidationException(
                    "Le document " + doc.getNumeroChrono() + " est bloqué par un Legal Hold actif.");
        }
        if (doc.getDateFinDua() == null || doc.getDateFinDua().isAfter(today)) {
            throw new GedValidationException(
                    "La DUA du document " + doc.getNumeroChrono() + " n'est pas encore échue.");
        }
        if (doc.getTypeDocument() != null
                && doc.getTypeDocument().getSortFinal() == DocumentRetentionDisposition.CONSERVATION_DEFINITIVE) {
            throw new GedValidationException(
                    "Le document " + doc.getNumeroChrono() + " relève de la CONSERVATION_DEFINITIVE.");
        }
    }

    private String nextBordereauNumber(String tenantId, LocalDate date) {
        long seq = bordereauRepository.countByTenantId(tenantId) + 1;
        String candidate;
        do {
            candidate = String.format("ELIM-%04d-%04d", date.getYear(), seq++);
        } while (bordereauRepository.existsByTenantIdAndNumeroBordereauIgnoreCase(tenantId, candidate));
        return candidate;
    }

    private void emitMakerChecker(GedBordereauEliminationEntity bordereau, String phase, Instant when) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("numeroBordereau", bordereau.getNumeroBordereau());
        details.put("phase", phase);
        details.put("statut", bordereau.getStatut().name());
        details.put("nbDocuments", bordereau.getNbDocuments());
        details.put("nbVersionsPurgees", bordereau.getNbVersionsPurgees());
        details.put("tailleTotaleOctets", bordereau.getTailleTotaleOctets());
        if (bordereau.getBordereauPdfSha256() != null) {
            details.put("bordereauPdfSha256", bordereau.getBordereauPdfSha256());
        }
        analyticsPort.recordMakerCheckerEvent(new GedMakerCheckerEvent(
                UUID.randomUUID(),
                "GED_BORDEREAU_ELIMINATION",
                bordereau.getId().toString(),
                bordereau.getMakerId(),
                bordereau.getCheckerId(),
                details,
                when
        ));
    }

    private void publishIndexEvent(UUID documentId, UUID versionId, String tenantId, boolean runOcr) {
        if (eventPublisher != null && documentId != null) {
            eventPublisher.publishEvent(new GedDocumentIndexEvent(documentId, versionId, tenantId, runOcr, false));
        }
    }

    private void publishDeleteIndexEvent(UUID documentId, String tenantId) {
        if (eventPublisher != null && documentId != null) {
            eventPublisher.publishEvent(new GedDocumentIndexEvent(documentId, null, tenantId, false, true));
        }
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (Exception ex) {
            throw new IllegalStateException("Algorithme SHA-256 indisponible", ex);
        }
    }
}
