package com.sodepa.erp.ged.core.courrier.application;

import com.sodepa.erp.ged.core.application.GedAuditChainService;
import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecCorrespondantEntity;
import com.sodepa.erp.ged.core.courrier.infrastructure.repo.GecCorrespondantRepository;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.CorrespondantResponse;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.CreateCorrespondantRequest;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.UpdateCorrespondantRequest;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Gestion de l'annuaire des correspondants externes et internes du Service Courrier (GEC).
 */
@Service
@ConditionalOnProperty(prefix = "ged.courrier", name = "enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class GecCorrespondantService {

    private static final Set<String> VALID_TYPES = Set.of(
            "PERSONNE_MORALE",
            "ADMINISTRATION",
            "PERSONNE_PHYSIQUE",
            "PARTENAIRE",
            "FOURNISSEUR",
            "AUTRE"
    );

    private final GecCorrespondantRepository correspondantRepository;
    private final GedIdentityPort identityPort;
    private final GedAuditChainService auditChainService;
    private final GecSupport support;

    @Transactional(readOnly = true)
    public List<CorrespondantResponse> list(boolean activeOnly) {
        GedActor actor = support.requireAnyPermission(
                identityPort, "VIEW_DOCUMENT_GED", "MANAGE_GEC_COURRIER", "IMPUTER_COURRIER_GEC");
        String tenantId = support.resolveTenant(actor);
        List<GecCorrespondantEntity> list = activeOnly
                ? correspondantRepository.findByTenantIdAndActifTrueOrderByRaisonSocialeAsc(tenantId)
                : correspondantRepository.findByTenantIdOrderByRaisonSocialeAsc(tenantId);
        return list.stream().map(CorrespondantResponse::from).toList();
    }

    @Transactional
    public CorrespondantResponse create(CreateCorrespondantRequest request, String clientIp) {
        identityPort.requirePermission("MANAGE_GEC_COURRIER");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = support.resolveTenant(actor);

        if (request == null || request.raisonSociale() == null || request.raisonSociale().isBlank()) {
            throw new GedValidationException("La raison sociale ou le nom du correspondant est obligatoire.");
        }
        String type = normalizeType(request.typeCorrespondant());
        String raisonSociale = request.raisonSociale().trim();
        if (correspondantRepository.existsByTenantIdAndRaisonSocialeIgnoreCase(tenantId, raisonSociale)) {
            throw new GedValidationException("Un correspondant portant cette raison sociale existe déjà : " + raisonSociale);
        }

        GecCorrespondantEntity saved = correspondantRepository.save(GecCorrespondantEntity.builder()
                .id(UUID.randomUUID())
                .tenantId(tenantId)
                .typeCorrespondant(type)
                .raisonSociale(raisonSociale)
                .contactNom(trimToNull(request.contactNom()))
                .email(trimToNull(request.email()))
                .telephone(trimToNull(request.telephone()))
                .adresse(trimToNull(request.adresse()))
                .actif(true)
                .creeLe(Instant.now())
                .build());

        auditChainService.record(
                tenantId,
                null,
                null,
                "GEC_CORRESPONDANT_CREATED",
                actor.userId(),
                support.safeActorUsername(actor),
                actor.unitCodes().isEmpty() ? null : actor.unitCodes().iterator().next(),
                ConfidentialityLevel.PUBLIC_INTERNE,
                DocumentLifecycleStatus.VALIDE_PUBLIE,
                false,
                true,
                clientIp,
                Map.of("correspondantId", saved.getId().toString(), "raisonSociale", saved.getRaisonSociale())
        );

        return CorrespondantResponse.from(saved);
    }

    @Transactional
    public CorrespondantResponse update(UUID id, UpdateCorrespondantRequest request, String clientIp) {
        identityPort.requirePermission("MANAGE_GEC_COURRIER");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = support.resolveTenant(actor);

        GecCorrespondantEntity entity = correspondantRepository.findByTenantIdAndId(tenantId, id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Correspondant introuvable."));

        if (request == null || request.raisonSociale() == null || request.raisonSociale().isBlank()) {
            throw new GedValidationException("La raison sociale du correspondant est obligatoire.");
        }
        String newRaison = request.raisonSociale().trim();
        if (!newRaison.equalsIgnoreCase(entity.getRaisonSociale())
                && correspondantRepository.existsByTenantIdAndRaisonSocialeIgnoreCase(tenantId, newRaison)) {
            throw new GedValidationException("Un autre correspondant utilise déjà cette raison sociale : " + newRaison);
        }

        entity.setTypeCorrespondant(normalizeType(request.typeCorrespondant()));
        entity.setRaisonSociale(newRaison);
        entity.setContactNom(trimToNull(request.contactNom()));
        entity.setEmail(trimToNull(request.email()));
        entity.setTelephone(trimToNull(request.telephone()));
        entity.setAdresse(trimToNull(request.adresse()));
        if (request.actif() != null) {
            entity.setActif(request.actif());
        }

        GecCorrespondantEntity saved = correspondantRepository.save(entity);
        auditChainService.record(
                tenantId,
                null,
                null,
                "GEC_CORRESPONDANT_UPDATED",
                actor.userId(),
                support.safeActorUsername(actor),
                actor.unitCodes().isEmpty() ? null : actor.unitCodes().iterator().next(),
                ConfidentialityLevel.PUBLIC_INTERNE,
                DocumentLifecycleStatus.VALIDE_PUBLIE,
                false,
                true,
                clientIp,
                Map.of("correspondantId", saved.getId().toString(), "actif", saved.isActif())
        );
        return CorrespondantResponse.from(saved);
    }

    @Transactional
    public CorrespondantResponse setActif(UUID id, boolean actif, String clientIp) {
        identityPort.requirePermission("MANAGE_GEC_COURRIER");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = support.resolveTenant(actor);

        GecCorrespondantEntity entity = correspondantRepository.findByTenantIdAndId(tenantId, id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Correspondant introuvable."));
        entity.setActif(actif);
        GecCorrespondantEntity saved = correspondantRepository.save(entity);

        auditChainService.record(
                tenantId,
                null,
                null,
                "GEC_CORRESPONDANT_STATUS_CHANGED",
                actor.userId(),
                support.safeActorUsername(actor),
                null,
                ConfidentialityLevel.PUBLIC_INTERNE,
                DocumentLifecycleStatus.VALIDE_PUBLIE,
                false,
                true,
                clientIp,
                Map.of("correspondantId", saved.getId().toString(), "actif", actif)
        );
        return CorrespondantResponse.from(saved);
    }

    private static String normalizeType(String rawType) {
        if (rawType == null || rawType.isBlank()) {
            throw new GedValidationException("Le type de correspondant est obligatoire.");
        }
        String normalized = rawType.trim().toUpperCase(Locale.ROOT);
        if (!VALID_TYPES.contains(normalized)) {
            throw new GedValidationException("Type de correspondant non supporté : " + normalized);
        }
        return normalized;
    }

    private static String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
