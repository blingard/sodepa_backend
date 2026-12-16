package com.sodepa.erp.ged.core.courrier.application;

import com.sodepa.erp.ged.core.application.GedAuditChainService;
import com.sodepa.erp.ged.core.application.GedDocumentCoreService;
import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecCorrespondantEntity;
import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecCourrierEntity;
import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecImputationEntity;
import com.sodepa.erp.ged.core.courrier.infrastructure.repo.GecCorrespondantRepository;
import com.sodepa.erp.ged.core.courrier.infrastructure.repo.GecCourrierRepository;
import com.sodepa.erp.ged.core.courrier.infrastructure.repo.GecImputationRepository;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.CourrierBannetteListResponse;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.CourrierDetailResponse;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.CourrierPieceAnnexeResponse;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.CourrierSummaryResponse;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.GecBannetteType;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.ImputationNodeResponse;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.CourrierSens;
import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;
import com.sodepa.erp.ged.core.domain.GedAclRight;
import com.sodepa.erp.ged.core.domain.GedPrincipalType;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentLienEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDossierEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentLienRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDossierRepository;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Service métier central du Service Courrier (GEC) :
 * enregistrement des courriers Arrivée/Départ/Interne, pièces annexes, liaison Arrivée ↔ Départ,
 * filtrage ACL strict des 6 bannettes métier et suivi du statut de traitement.
 */
@Service
@ConditionalOnProperty(prefix = "ged.courrier", name = "enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class GecCourrierService {

    private static final Set<String> VALID_CANALS = Set.of(
            "PHYSIQUE", "EMAIL", "PORTAIL", "FAX", "COURSIER");
    private static final Set<String> VALID_PRIORITES = Set.of(
            "NORMALE", "URGENTE", "TRES_URGENTE");
    private static final Set<String> VALID_STATUTS_TRAITEMENT = Set.of(
            "A_ENREGISTRER", "ENREGISTRE", "EN_COURS_IMPUTATION",
            "EN_ATTENTE_SIGNATURE", "PRET_EXPEDITION", "EXPEDIE", "TRAITE", "CLOTURE", "ARCHIVE");

    private final GecCourrierRepository courrierRepository;
    private final GecCorrespondantRepository correspondantRepository;
    private final GecImputationRepository imputationRepository;
    private final GedDossierRepository dossierRepository;
    private final GedDocumentLienRepository lienRepository;
    private final GedDocumentCoreService documentCoreService;
    private final GedIdentityPort identityPort;
    private final GedAuditChainService auditChainService;
    private final GedProperties gedProperties;
    private final GecSupport support;

    public record AnnexUpload(
            String filename,
            byte[] contentBytes
    ) {
    }

    public record RegisterCourrierCommand(
            CourrierSens sens,
            String titre,
            String description,
            UUID dossierId,
            UUID correspondantId,
            String uniteEmettriceCode,
            String uniteDestinataireCode,
            String canal,
            String priorite,
            ConfidentialityLevel niveauConfidentialite,
            String referenceExterne,
            LocalDate dateCourrier,
            LocalDate dateReceptionEnvoi,
            LocalDate dateEcheanceSla,
            UUID courrierLieId,
            boolean finaliserEnregistrement,
            boolean pretPourSignature,
            String mainFilename,
            byte[] mainFileBytes,
            List<AnnexUpload> annexes,
            String expediteurLibre
    ) {
        /** Sans expéditeur libre : il vient du correspondant, sinon de l'unité émettrice. */
        public RegisterCourrierCommand(CourrierSens sens, String titre, String description, UUID dossierId,
                                       UUID correspondantId, String uniteEmettriceCode, String uniteDestinataireCode,
                                       String canal, String priorite, ConfidentialityLevel niveauConfidentialite,
                                       String referenceExterne, LocalDate dateCourrier, LocalDate dateReceptionEnvoi,
                                       LocalDate dateEcheanceSla, UUID courrierLieId, boolean finaliserEnregistrement,
                                       boolean pretPourSignature, String mainFilename, byte[] mainFileBytes,
                                       List<AnnexUpload> annexes) {
            this(sens, titre, description, dossierId, correspondantId, uniteEmettriceCode, uniteDestinataireCode,
                    canal, priorite, niveauConfidentialite, referenceExterne, dateCourrier, dateReceptionEnvoi,
                    dateEcheanceSla, courrierLieId, finaliserEnregistrement, pretPourSignature, mainFilename,
                    mainFileBytes, annexes, null);
        }
    }

    @Transactional
    public CourrierDetailResponse enregistrerCourrier(RegisterCourrierCommand cmd, String clientIp) {
        return createCourrierInternal(cmd, "MANAGE_GEC_COURRIER", clientIp);
    }

    @Transactional
    public CourrierDetailResponse creerReponse(UUID courrierArriveeId, RegisterCourrierCommand baseCmd, String clientIp) {
        GedActor actor = support.requireAnyPermission(
                identityPort, "MANAGE_GEC_COURRIER", "IMPUTER_COURRIER_GEC", "ARCHIVE_DOCUMENT_GED");
        String tenantId = support.resolveTenant(actor);

        GecCourrierEntity sourceArrivee = courrierRepository.findDetailedByIdAndTenantId(courrierArriveeId, tenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Courrier d'origine introuvable."));
        documentCoreService.enforceDocumentRight(actor, sourceArrivee.getDocument(), GedAclRight.READ,
                "GEC_COURRIER_RESPONSE_DENIED", clientIp);

        String requiredPermission = identityPort.hasPermission("MANAGE_GEC_COURRIER")
                ? "MANAGE_GEC_COURRIER"
                : (identityPort.hasPermission("IMPUTER_COURRIER_GEC") ? "IMPUTER_COURRIER_GEC" : "ARCHIVE_DOCUMENT_GED");

        RegisterCourrierCommand effectiveCmd = new RegisterCourrierCommand(
                CourrierSens.DEPART,
                baseCmd.titre(),
                baseCmd.description(),
                baseCmd.dossierId() != null ? baseCmd.dossierId()
                        : (sourceArrivee.getDocument().getDossier() != null ? sourceArrivee.getDocument().getDossier().getId() : null),
                baseCmd.correspondantId() != null ? baseCmd.correspondantId()
                        : (sourceArrivee.getCorrespondant() != null ? sourceArrivee.getCorrespondant().getId() : null),
                baseCmd.uniteEmettriceCode(),
                baseCmd.uniteDestinataireCode(),
                baseCmd.canal(),
                baseCmd.priorite() != null ? baseCmd.priorite() : sourceArrivee.getPriorite(),
                baseCmd.niveauConfidentialite(),
                baseCmd.referenceExterne() != null ? baseCmd.referenceExterne() : sourceArrivee.getNumeroRegistre(),
                baseCmd.dateCourrier(),
                baseCmd.dateReceptionEnvoi(),
                baseCmd.dateEcheanceSla(),
                sourceArrivee.getId(),
                true,
                baseCmd.pretPourSignature(),
                baseCmd.mainFilename(),
                baseCmd.mainFileBytes(),
                baseCmd.annexes()
        );

        CourrierDetailResponse reponse = createCourrierInternal(effectiveCmd, requiredPermission, clientIp);

        GecCourrierEntity departEntity = courrierRepository.findDetailedByIdAndTenantId(reponse.courrier().id(), tenantId)
                .orElseThrow();

        // Lien documentaire bidirectionnel + droit d'accès au Service Courrier pour l'expédition/bordereau
        Instant now = Instant.now();
        lienRepository.save(GedDocumentLienEntity.builder()
                .id(UUID.randomUUID())
                .document(departEntity.getDocument())
                .typeCible("GEC_COURRIER")
                .cibleId(sourceArrivee.getId().toString())
                .roleLien("REPONSE_COURRIER")
                .creeLe(now)
                .build());
        support.grantDocumentAclIfMissing(
                departEntity.getDocument().getId(),
                GedPrincipalType.UNIT,
                gedProperties.getCourrier().getUniteCourrierCode(),
                List.of(GedAclRight.READ, GedAclRight.DOWNLOAD),
                actor.userId(),
                now
        );

        if (sourceArrivee.getCourrierLieId() == null) {
            sourceArrivee.setCourrierLieId(departEntity.getId());
            courrierRepository.save(sourceArrivee);
        }

        return getDetail(departEntity.getId(), clientIp);
    }

    private CourrierDetailResponse createCourrierInternal(
            RegisterCourrierCommand cmd,
            String requiredPermission,
            String clientIp
    ) {
        identityPort.requirePermission(requiredPermission);
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = support.resolveTenant(actor);

        if (cmd == null || cmd.sens() == null) {
            throw new GedValidationException("Le sens du courrier (ARRIVEE, DEPART, INTERNE) est obligatoire.");
        }
        if (cmd.titre() == null || cmd.titre().isBlank() || cmd.titre().length() > 300) {
            throw new GedValidationException("L'objet/titre du courrier est obligatoire (max 300 caractères).");
        }
        if (cmd.mainFileBytes() == null || cmd.mainFileBytes().length == 0) {
            throw new GedValidationException("La pièce principale numérisée/rédigée du courrier est obligatoire.");
        }

        GecCorrespondantEntity correspondant = null;
        if (cmd.correspondantId() != null) {
            correspondant = correspondantRepository.findByTenantIdAndId(tenantId, cmd.correspondantId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Correspondant introuvable."));
        }

        GecCourrierEntity linkedCourrier = null;
        if (cmd.courrierLieId() != null) {
            linkedCourrier = courrierRepository.findDetailedByIdAndTenantId(cmd.courrierLieId(), tenantId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Courrier lié introuvable."));
            documentCoreService.enforceDocumentRight(actor, linkedCourrier.getDocument(), GedAclRight.READ,
                    "GEC_COURRIER_LINK_DENIED", clientIp);
        }

        UUID targetDossierId = resolveCourrierDossierId(tenantId, cmd.dossierId());
        String typeCode = resolveDocumentTypeCode(cmd.sens());
        String uniteEmettrice = resolveEmittingUnit(cmd.uniteEmettriceCode(), actor);
        String validDestUnit = (cmd.uniteDestinataireCode() != null && !cmd.uniteDestinataireCode().isBlank())
                ? support.validateActiveUnit(cmd.uniteDestinataireCode())
                : null;

        Map<String, Object> metadata = buildTypeMetadata(cmd, correspondant, validDestUnit);

        GedDocumentCoreService.DocumentCreationResult createdDoc = documentCoreService.creerDocumentModule(
                new GedDocumentCoreService.CreateDocumentCommand(
                        null,
                        typeCode,
                        targetDossierId,
                        cmd.titre().trim(),
                        cmd.description(),
                        uniteEmettrice,
                        cmd.niveauConfidentialite(),
                        metadata,
                        linkedCourrier != null ? "GEC_COURRIER" : null,
                        linkedCourrier != null ? linkedCourrier.getId().toString() : null,
                        linkedCourrier != null ? "COURRIER_LIE" : null,
                        "Enregistrement initial GEC (" + cmd.sens().name() + ")"
                ),
                requiredPermission,
                null,
                null,
                cmd.mainFilename(),
                new ByteArrayInputStream(cmd.mainFileBytes()),
                "GEC_COURRIER_REGISTERED",
                clientIp
        );

        GedDocumentEntity document = createdDoc.document();
        String numeroRegistre = document.getNumeroChrono();
        if (numeroRegistre.length() > 60) {
            numeroRegistre = numeroRegistre.substring(0, 60);
        }
        if (courrierRepository.existsByNumeroRegistreIgnoreCase(numeroRegistre)) {
            throw new GedValidationException("Numéro de registre courrier déjà attribué : " + numeroRegistre);
        }

        LocalDate today = LocalDate.now();
        LocalDate receptionEnvoi = cmd.dateReceptionEnvoi() != null ? cmd.dateReceptionEnvoi() : today;
        LocalDate dateCourrier = cmd.dateCourrier() != null ? cmd.dateCourrier() : receptionEnvoi;
        LocalDate echeanceSla = cmd.dateEcheanceSla() != null
                ? cmd.dateEcheanceSla()
                : receptionEnvoi.plusDays(gedProperties.getCourrier().getSlaDefautJours());
        if (echeanceSla.isBefore(receptionEnvoi)) {
            throw new GedValidationException("La date d'échéance SLA ne peut pas être antérieure à la date de réception/envoi.");
        }

        String canal = normalizeEnumString(cmd.canal(), VALID_CANALS, "PHYSIQUE", "Canal courrier");
        String priorite = normalizeEnumString(cmd.priorite(), VALID_PRIORITES, "NORMALE", "Priorité courrier");
        String initialStatus = resolveInitialStatus(cmd);

        GecCourrierEntity savedCourrier = courrierRepository.save(GecCourrierEntity.builder()
                .id(UUID.randomUUID())
                .document(document)
                .sens(cmd.sens())
                .numeroRegistre(numeroRegistre)
                .canal(canal)
                .priorite(priorite)
                .correspondant(correspondant)
                .referenceExterne(cmd.referenceExterne() != null ? cmd.referenceExterne().trim() : null)
                .dateCourrier(dateCourrier)
                .dateReceptionEnvoi(receptionEnvoi)
                .dateEcheanceSla(echeanceSla)
                .statutTraitement(initialStatus)
                .courrierLieId(linkedCourrier != null ? linkedCourrier.getId() : null)
                .build());

        Instant now = Instant.now();
        // Droit d'accès du Service Courrier et de l'unité émettrice/destinataire explicite
        support.grantDocumentAclIfMissing(
                document.getId(),
                GedPrincipalType.UNIT,
                uniteEmettrice,
                List.of(GedAclRight.READ, GedAclRight.DOWNLOAD, GedAclRight.WRITE),
                actor.userId(),
                now
        );
        if (validDestUnit != null) {
            support.grantDocumentAclIfMissing(
                    document.getId(),
                    GedPrincipalType.UNIT,
                    validDestUnit,
                    List.of(GedAclRight.READ, GedAclRight.DOWNLOAD, GedAclRight.COMMENT),
                    actor.userId(),
                    now
            );
        }

        // Pièces annexes numérisées liées
        if (cmd.annexes() != null) {
            int idx = 1;
            for (AnnexUpload annex : cmd.annexes()) {
                if (annex == null || annex.contentBytes() == null || annex.contentBytes().length == 0) {
                    continue;
                }
                String annexTitle = (cmd.titre().trim() + " — Annexe " + idx++).trim();
                if (annexTitle.length() > 300) {
                    annexTitle = annexTitle.substring(0, 300);
                }
                Map<String, Object> annexMeta = new HashMap<>(metadata);
                annexMeta.put("objet", annexTitle);
                GedDocumentCoreService.DocumentCreationResult annexDoc = documentCoreService.creerDocumentModule(
                        new GedDocumentCoreService.CreateDocumentCommand(
                                null,
                                typeCode,
                                targetDossierId,
                                annexTitle,
                                "Pièce annexe du courrier " + numeroRegistre,
                                uniteEmettrice,
                                document.getNiveauConfidentialite(),
                                annexMeta,
                                "GEC_COURRIER",
                                savedCourrier.getId().toString(),
                                "ANNEXE_COURRIER",
                                "Annexe GEC rattachée à " + numeroRegistre
                        ),
                        requiredPermission,
                        null,
                        null,
                        annex.filename(),
                        new ByteArrayInputStream(annex.contentBytes()),
                        "GEC_COURRIER_ANNEX_ADDED",
                        clientIp
                );
                support.grantDocumentAclIfMissing(
                        annexDoc.document().getId(),
                        GedPrincipalType.UNIT,
                        uniteEmettrice,
                        List.of(GedAclRight.READ, GedAclRight.DOWNLOAD, GedAclRight.WRITE),
                        actor.userId(),
                        now
                );
                if (validDestUnit != null) {
                    support.grantDocumentAclIfMissing(
                            annexDoc.document().getId(),
                            GedPrincipalType.UNIT,
                            validDestUnit,
                            List.of(GedAclRight.READ, GedAclRight.DOWNLOAD, GedAclRight.COMMENT),
                            actor.userId(),
                            now
                    );
                }
            }
        }

        support.recordCourrierMetricSafe(savedCourrier, uniteEmettrice, "ENREGISTRE", null, null);
        return getDetail(savedCourrier.getId(), clientIp);
    }

    @Transactional(readOnly = true)
    public CourrierBannetteListResponse listByBannette(
            GecBannetteType bannette,
            CourrierSens sensFilter,
            String search
    ) {
        GedActor actor = support.requireAnyPermission(
                identityPort, "VIEW_DOCUMENT_GED", "MANAGE_GEC_COURRIER", "IMPUTER_COURRIER_GEC");
        String tenantId = support.resolveTenant(actor);
        GecBannetteType activeBannette = bannette != null ? bannette : GecBannetteType.TOUS;
        LocalDate today = LocalDate.now();
        String needle = (search != null && !search.isBlank()) ? search.trim().toLowerCase(Locale.ROOT) : null;

        List<GecCourrierEntity> raw = sensFilter != null
                ? courrierRepository.findAllByTenantIdAndSensOrderByRecent(tenantId, sensFilter)
                : courrierRepository.findAllByTenantIdOrderByRecent(tenantId);

        List<GecCourrierEntity> readable = raw.stream()
                .filter(c -> support.canAccessCourrier(documentCoreService, actor, c))
                .filter(c -> matchesSearch(c, needle))
                .toList();

        List<UUID> visibleIds = readable.stream().map(GecCourrierEntity::getId).toList();
        Map<UUID, List<GecImputationEntity>> imputationsByCourrier = new HashMap<>();
        if (!visibleIds.isEmpty()) {
            for (GecImputationEntity imp : imputationRepository.findByCourrierIdInAndTenantIdOrderByCreeLeAsc(visibleIds, tenantId)) {
                imputationsByCourrier.computeIfAbsent(imp.getCourrier().getId(), k -> new ArrayList<>()).add(imp);
            }
        }

        Map<GecBannetteType, Long> counters = new EnumMap<>(GecBannetteType.class);
        for (GecBannetteType b : GecBannetteType.values()) {
            counters.put(b, 0L);
        }

        List<CourrierSummaryResponse> items = new ArrayList<>();
        for (GecCourrierEntity courrier : readable) {
            List<GecImputationEntity> imps = imputationsByCourrier.getOrDefault(courrier.getId(), List.of());
            int totalImp = imps.size();
            int openImp = (int) imps.stream()
                    .filter(i -> !"TRAITEE".equals(i.getStatut()) && !"ANNULEE".equals(i.getStatut()))
                    .count();

            for (GecBannetteType type : GecBannetteType.values()) {
                if (belongsToBannette(courrier, imps, type, actor, today)) {
                    counters.merge(type, 1L, Long::sum);
                }
            }

            if (belongsToBannette(courrier, imps, activeBannette, actor, today)) {
                items.add(CourrierSummaryResponse.from(courrier, totalImp, openImp, today));
            }
        }

        return new CourrierBannetteListResponse(activeBannette, items, counters);
    }

    @Transactional(readOnly = true)
    public CourrierDetailResponse getDetail(UUID courrierId, String clientIp) {
        GedActor actor = support.requireAnyPermission(
                identityPort, "VIEW_DOCUMENT_GED", "MANAGE_GEC_COURRIER", "IMPUTER_COURRIER_GEC");
        String tenantId = support.resolveTenant(actor);

        GecCourrierEntity courrier = courrierRepository.findDetailedByIdAndTenantId(courrierId, tenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Courrier introuvable."));
        documentCoreService.enforceDocumentRight(actor, courrier.getDocument(), GedAclRight.READ,
                "GEC_COURRIER_READ_DENIED", clientIp);

        LocalDate today = LocalDate.now();
        List<GecImputationEntity> flatImps = imputationRepository.findByCourrierIdAndTenantIdOrderByCreeLeAsc(courrierId, tenantId);
        List<ImputationNodeResponse> impTree = GecImputationService.buildImputationTree(flatImps);
        int openImp = (int) flatImps.stream()
                .filter(i -> !"TRAITEE".equals(i.getStatut()) && !"ANNULEE".equals(i.getStatut()))
                .count();

        List<CourrierPieceAnnexeResponse> annexes = lienRepository
                .findByTypeCibleAndCibleId("GEC_COURRIER", courrierId.toString())
                .stream()
                .filter(l -> documentCoreService.hasDocumentRight(actor, l.getDocument(), GedAclRight.READ))
                .map(l -> new CourrierPieceAnnexeResponse(
                        l.getId(),
                        l.getDocument().getId(),
                        l.getDocument().getNumeroChrono(),
                        l.getDocument().getTitre(),
                        l.getRoleLien(),
                        l.getCreeLe()
                ))
                .toList();

        CourrierSummaryResponse linkedSummary = null;
        if (courrier.getCourrierLieId() != null) {
            linkedSummary = courrierRepository.findDetailedByIdAndTenantId(courrier.getCourrierLieId(), tenantId)
                    .filter(linked -> support.canAccessCourrier(documentCoreService, actor, linked))
                    .map(linked -> {
                        List<GecImputationEntity> linkedImps = imputationRepository
                                .findByCourrierIdAndTenantIdOrderByCreeLeAsc(linked.getId(), tenantId);
                        int linkedOpen = (int) linkedImps.stream()
                                .filter(i -> !"TRAITEE".equals(i.getStatut()) && !"ANNULEE".equals(i.getStatut()))
                                .count();
                        return CourrierSummaryResponse.from(linked, linkedImps.size(), linkedOpen, today);
                    })
                    .orElse(null);
        }

        return new CourrierDetailResponse(
                CourrierSummaryResponse.from(courrier, flatImps.size(), openImp, today),
                impTree,
                annexes,
                linkedSummary
        );
    }

    @Transactional
    public CourrierDetailResponse validerEnregistrement(UUID courrierId, String clientIp) {
        return updateStatutTraitement(courrierId, "ENREGISTRE", clientIp);
    }

    @Transactional
    public CourrierDetailResponse updateStatutTraitement(UUID courrierId, String rawStatut, String clientIp) {
        identityPort.requirePermission("MANAGE_GEC_COURRIER");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = support.resolveTenant(actor);

        if (rawStatut == null || rawStatut.isBlank()) {
            throw new GedValidationException("Le statut de traitement cible est obligatoire.");
        }
        String newStatus = rawStatut.trim().toUpperCase(Locale.ROOT);
        if (!VALID_STATUTS_TRAITEMENT.contains(newStatus)) {
            throw new GedValidationException("Statut de traitement courrier inconnu : " + newStatus);
        }

        GecCourrierEntity courrier = courrierRepository.findDetailedByIdAndTenantId(courrierId, tenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Courrier introuvable."));
        GedDocumentEntity doc = courrier.getDocument();
        documentCoreService.enforceDocumentRight(actor, doc, GedAclRight.READ,
                "GEC_COURRIER_STATUT_DENIED", clientIp);

        if (("EXPEDIE".equals(newStatus) || "PRET_EXPEDITION".equals(newStatus))
                && courrier.getSens() != CourrierSens.DEPART) {
            throw new GedValidationException("Le statut '" + newStatus + "' s'applique uniquement aux courriers Départ.");
        }

        courrier.setStatutTraitement(newStatus);
        courrierRepository.save(courrier);

        if (support.isClosedStatus(newStatus)) {
            Double delaiTraitementH = doc.getCreeLe() != null
                    ? Math.max(0.0, Duration.between(doc.getCreeLe(), Instant.now()).toMinutes() / 60.0)
                    : null;
            boolean slaRespected = courrier.getDateEcheanceSla() == null
                    || !LocalDate.now().isAfter(courrier.getDateEcheanceSla());
            support.recordCourrierMetricSafe(
                    courrier,
                    doc.getUniteEmettriceCode(),
                    slaRespected ? "CLOTURE_DANS_DELAI" : "CLOTURE_HORS_DELAI",
                    null,
                    delaiTraitementH
            );
        }

        auditChainService.record(
                tenantId,
                doc.getId(),
                doc.getVersionCouranteId(),
                "GEC_COURRIER_STATUS_UPDATED",
                actor.userId(),
                support.safeActorUsername(actor),
                doc.getUniteEmettriceCode(),
                doc.getNiveauConfidentialite(),
                doc.getStatutCycleVie(),
                false,
                true,
                clientIp,
                Map.of("courrierId", courrier.getId().toString(), "statutTraitement", newStatus)
        );

        return getDetail(courrierId, clientIp);
    }

    @Transactional(readOnly = true)
    public GecCourrierEntity loadReadableCourrier(UUID courrierId, String clientIp) {
        GedActor actor = support.requireAnyPermission(
                identityPort, "VIEW_DOCUMENT_GED", "MANAGE_GEC_COURRIER", "IMPUTER_COURRIER_GEC");
        String tenantId = support.resolveTenant(actor);
        GecCourrierEntity courrier = courrierRepository.findDetailedByIdAndTenantId(courrierId, tenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Courrier introuvable."));
        documentCoreService.enforceDocumentRight(actor, courrier.getDocument(), GedAclRight.READ,
                "GEC_COURRIER_READ_DENIED", clientIp);
        return courrier;
    }

    private boolean belongsToBannette(
            GecCourrierEntity c,
            List<GecImputationEntity> imps,
            GecBannetteType bannette,
            GedActor actor,
            LocalDate today
    ) {
        String st = c.getStatutTraitement();
        DocumentLifecycleStatus lifecycle = c.getDocument().getStatutCycleVie();
        boolean closed = support.isClosedStatus(st);
        boolean activeNonCancelledImp = imps.stream().anyMatch(i -> !"ANNULEE".equals(i.getStatut()));

        return switch (bannette) {
            case A_ENREGISTRER -> "A_ENREGISTRER".equals(st);
            case A_IMPUTER -> c.getSens() == CourrierSens.ARRIVEE
                    && !closed
                    && ("ENREGISTRE".equals(st) || "A_IMPUTER".equals(st))
                    && !activeNonCancelledImp;
            case MES_IMPUTATIONS -> !closed && imps.stream().anyMatch(i ->
                    ("EN_ATTENTE".equals(i.getStatut()) || "EN_COURS".equals(i.getStatut()))
                            && (actor.unitCodes().contains(i.getUniteDestinataireCode())
                            || (i.getPosteDestinataireCode() != null && actor.posteCodes().contains(i.getPosteDestinataireCode())))
            );
            case EN_ATTENTE_SIGNATURE -> !closed && ("EN_ATTENTE_SIGNATURE".equals(st)
                    || lifecycle == DocumentLifecycleStatus.A_SIGNER
                    || lifecycle == DocumentLifecycleStatus.EN_VALIDATION);
            case A_EXPEDIER -> c.getSens() == CourrierSens.DEPART
                    && !"EXPEDIE".equals(st) && !"CLOTURE".equals(st) && !"ARCHIVE".equals(st)
                    && ("PRET_EXPEDITION".equals(st) || lifecycle.allowsExternalExposure());
            case EN_RETARD -> !closed
                    && c.getDateEcheanceSla() != null
                    && c.getDateEcheanceSla().isBefore(today);
            case TOUS -> true;
        };
    }

    private boolean matchesSearch(GecCourrierEntity c, String needle) {
        if (needle == null) {
            return true;
        }
        return containsIgnoreCase(c.getNumeroRegistre(), needle)
                || containsIgnoreCase(c.getDocument().getTitre(), needle)
                || containsIgnoreCase(c.getReferenceExterne(), needle)
                || (c.getCorrespondant() != null && containsIgnoreCase(c.getCorrespondant().getRaisonSociale(), needle));
    }

    private static boolean containsIgnoreCase(String source, String needle) {
        return source != null && source.toLowerCase(Locale.ROOT).contains(needle);
    }

    private UUID resolveCourrierDossierId(String tenantId, UUID requestedDossierId) {
        if (requestedDossierId != null) {
            return requestedDossierId;
        }
        return dossierRepository.findByTenantIdAndCodeIgnoreCase(tenantId, "COURRIER")
                .map(GedDossierEntity::getId)
                .orElse(null);
    }

    private static String resolveDocumentTypeCode(CourrierSens sens) {
        return switch (sens) {
            case ARRIVEE -> "COURRIER_ARRIVEE";
            case DEPART -> "COURRIER_DEPART";
            case INTERNE -> "COURRIER_INTERNE";
        };
    }

    private String resolveEmittingUnit(String requestedUnit, GedActor actor) {
        if (requestedUnit != null && !requestedUnit.isBlank()) {
            return requestedUnit.trim().toUpperCase(Locale.ROOT);
        }
        if (!actor.unitCodes().isEmpty()) {
            return actor.unitCodes().iterator().next();
        }
        return gedProperties.getCourrier().getUniteCourrierCode();
    }

    private Map<String, Object> buildTypeMetadata(
            RegisterCourrierCommand cmd,
            GecCorrespondantEntity correspondant,
            String validDestUnit
    ) {
        Map<String, Object> meta = new HashMap<>();
        String objet = cmd.titre().trim();
        meta.put("objet", objet);
        if (cmd.referenceExterne() != null && !cmd.referenceExterne().isBlank()) {
            meta.put("referenceExterne", cmd.referenceExterne().trim());
        }
        switch (cmd.sens()) {
            case ARRIVEE -> meta.put("expediteur",
                    correspondant != null ? correspondant.getRaisonSociale()
                            : cmd.expediteurLibre() != null && !cmd.expediteurLibre().isBlank()
                            ? tronquer(cmd.expediteurLibre().strip(), 300)
                            : (cmd.uniteEmettriceCode() != null && !cmd.uniteEmettriceCode().isBlank()
                            ? cmd.uniteEmettriceCode().trim()
                            : "Correspondant externe"));
            case DEPART -> meta.put("destinataire",
                    correspondant != null ? correspondant.getRaisonSociale()
                            : (validDestUnit != null ? validDestUnit : "Destinataire externe"));
            case INTERNE -> {
                if (cmd.uniteEmettriceCode() != null && !cmd.uniteEmettriceCode().isBlank()) {
                    meta.put("uniteOrigine", cmd.uniteEmettriceCode().trim().toUpperCase(Locale.ROOT));
                }
                if (validDestUnit != null) {
                    meta.put("uniteDestinataire", validDestUnit);
                }
            }
        }
        return meta;
    }

    private static String tronquer(String valeur, int max) {
        return valeur.length() <= max ? valeur : valeur.substring(0, max);
    }

    private static String resolveInitialStatus(RegisterCourrierCommand cmd) {
        if (!cmd.finaliserEnregistrement()) {
            return "A_ENREGISTRER";
        }
        if (cmd.pretPourSignature()) {
            return "EN_ATTENTE_SIGNATURE";
        }
        return switch (cmd.sens()) {
            case ARRIVEE -> "ENREGISTRE";
            case DEPART -> "PRET_EXPEDITION";
            case INTERNE -> "ENREGISTRE";
        };
    }

    private static String normalizeEnumString(String raw, Set<String> allowed, String defaultVal, String field) {
        if (raw == null || raw.isBlank()) {
            return defaultVal;
        }
        String norm = raw.trim().toUpperCase(Locale.ROOT);
        if (!allowed.contains(norm)) {
            throw new GedValidationException(field + " invalide : " + norm);
        }
        return norm;
    }
}
