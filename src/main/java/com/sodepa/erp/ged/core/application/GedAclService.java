package com.sodepa.erp.ged.core.application;

import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.GedAclRight;
import com.sodepa.erp.ged.core.domain.GedAclTargetType;
import com.sodepa.erp.ged.core.domain.GedPipelineEvents.GedDocumentIndexEvent;
import com.sodepa.erp.ged.core.domain.GedPipelineEvents.GedFolderAclChangedEvent;
import com.sodepa.erp.ged.core.domain.GedPrincipalType;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAclEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAclRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDossierRepository;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Service d'administration des règles ACL granulaires (exige {@code MANAGE_GED_ACL}).
 */
@Service
public class GedAclService {

    private final GedAclRepository aclRepository;
    private final GedDocumentRepository documentRepository;
    private final GedDossierRepository dossierRepository;
    private final GedIdentityPort identityPort;
    private final GedAuditChainService auditChainService;
    private final GedProperties properties;
    private final ApplicationEventPublisher eventPublisher;

    @Autowired
    public GedAclService(
            GedAclRepository aclRepository,
            GedDocumentRepository documentRepository,
            GedDossierRepository dossierRepository,
            GedIdentityPort identityPort,
            GedAuditChainService auditChainService,
            GedProperties properties,
            @Autowired(required = false) ApplicationEventPublisher eventPublisher
    ) {
        this.aclRepository = aclRepository;
        this.documentRepository = documentRepository;
        this.dossierRepository = dossierRepository;
        this.identityPort = identityPort;
        this.auditChainService = auditChainService;
        this.properties = properties;
        this.eventPublisher = eventPublisher;
    }

    public GedAclService(
            GedAclRepository aclRepository,
            GedDocumentRepository documentRepository,
            GedDossierRepository dossierRepository,
            GedIdentityPort identityPort,
            GedAuditChainService auditChainService,
            GedProperties properties
    ) {
        this(aclRepository, documentRepository, dossierRepository, identityPort, auditChainService, properties, null);
    }

    public record GrantAclCommand(
            GedAclTargetType cibleType,
            UUID cibleId,
            GedPrincipalType principalType,
            String principalId,
            GedAclRight droit,
            boolean deny,
            Instant expireLe
    ) {
    }

    @Transactional(readOnly = true)
    public List<GedAclEntity> listAcl(GedAclTargetType cibleType, UUID cibleId) {
        identityPort.requirePermission("MANAGE_GED_ACL");
        if (cibleType == null || cibleId == null) {
            throw new GedValidationException("cibleType et cibleId sont obligatoires.");
        }
        return aclRepository.findByCibleTypeAndCibleId(cibleType, cibleId);
    }

    @Transactional
    public GedAclEntity upsertAcl(GrantAclCommand cmd, String clientIp) {
        identityPort.requirePermission("MANAGE_GED_ACL");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);

        if (cmd == null || cmd.cibleType() == null || cmd.cibleId() == null
                || cmd.principalType() == null || cmd.principalId() == null || cmd.principalId().isBlank()
                || cmd.droit() == null) {
            throw new GedValidationException("Tous les champs de la règle ACL sont obligatoires.");
        }
        if (cmd.principalId().trim().length() > 120) {
            throw new GedValidationException("Identifiant principal ACL trop long (max 120 caractères).");
        }
        if (cmd.expireLe() != null && !cmd.expireLe().isAfter(Instant.now())) {
            throw new GedValidationException("La date d'expiration de l'ACL doit être future.");
        }

        verifyTargetExists(tenantId, cmd.cibleType(), cmd.cibleId());

        String normalizedPrincipal = cmd.principalId().trim();
        GedAclEntity existing = aclRepository.findByCibleTypeAndCibleId(cmd.cibleType(), cmd.cibleId())
                .stream()
                .filter(a -> a.getPrincipalType() == cmd.principalType()
                        && a.getPrincipalId().equalsIgnoreCase(normalizedPrincipal)
                        && a.getDroit() == cmd.droit())
                .findFirst()
                .orElse(null);

        GedAclEntity entity = existing != null ? existing : GedAclEntity.builder()
                .id(UUID.randomUUID())
                .cibleType(cmd.cibleType())
                .cibleId(cmd.cibleId())
                .principalType(cmd.principalType())
                .principalId(normalizedPrincipal)
                .droit(cmd.droit())
                .creeLe(Instant.now())
                .build();

        entity.setDeny(cmd.deny());
        entity.setExpireLe(cmd.expireLe());
        entity.setAccordePar(actor.userId());

        GedAclEntity saved = aclRepository.save(entity);
        auditChainService.record(
                tenantId,
                cmd.cibleType() == GedAclTargetType.DOCUMENT ? cmd.cibleId() : null,
                null,
                "GED_ACL_UPSERTED",
                actor.userId(),
                actor.username(),
                firstUnit(actor),
                ConfidentialityLevel.CONFIDENTIEL,
                null,
                false,
                true,
                clientIp,
                Map.of(
                        "aclId", saved.getId().toString(),
                        "cibleType", saved.getCibleType().name(),
                        "cibleId", saved.getCibleId().toString(),
                        "principalType", saved.getPrincipalType().name(),
                        "principalId", saved.getPrincipalId(),
                        "droit", saved.getDroit().name(),
                        "deny", saved.isDeny()
                )
        );
        publishAclReindexEvent(tenantId, saved.getCibleType(), saved.getCibleId());
        return saved;
    }

    @Transactional
    public void revokeAcl(UUID aclId, String clientIp) {
        identityPort.requirePermission("MANAGE_GED_ACL");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);

        GedAclEntity acl = aclRepository.findById(aclId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Règle ACL introuvable."));
        aclRepository.delete(acl);

        auditChainService.record(
                tenantId,
                acl.getCibleType() == GedAclTargetType.DOCUMENT ? acl.getCibleId() : null,
                null,
                "GED_ACL_REVOKED",
                actor.userId(),
                actor.username(),
                firstUnit(actor),
                ConfidentialityLevel.CONFIDENTIEL,
                null,
                false,
                true,
                clientIp,
                Map.of(
                        "aclId", acl.getId().toString(),
                        "cibleType", acl.getCibleType().name(),
                        "cibleId", acl.getCibleId().toString(),
                        "principalId", acl.getPrincipalId(),
                        "droit", acl.getDroit().name()
                )
        );
        publishAclReindexEvent(tenantId, acl.getCibleType(), acl.getCibleId());
    }

    private void publishAclReindexEvent(String tenantId, GedAclTargetType targetType, UUID cibleId) {
        if (eventPublisher == null || cibleId == null) {
            return;
        }
        if (targetType == GedAclTargetType.DOCUMENT) {
            eventPublisher.publishEvent(new GedDocumentIndexEvent(cibleId, null, tenantId, false, false));
        } else if (targetType == GedAclTargetType.DOSSIER) {
            eventPublisher.publishEvent(new GedFolderAclChangedEvent(cibleId, tenantId));
        }
    }

    private void verifyTargetExists(String tenantId, GedAclTargetType type, UUID cibleId) {
        boolean exists = switch (type) {
            case DOCUMENT -> documentRepository.findByTenantIdAndId(tenantId, cibleId).isPresent();
            case DOSSIER -> dossierRepository.findByTenantIdAndId(tenantId, cibleId).isPresent();
        };
        if (!exists) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Cible ACL introuvable : " + cibleId);
        }
    }

    private String resolveTenant(GedActor actor) {
        if (!properties.getMultiTenant().isEnabled() || actor.tenantId() == null || actor.tenantId().isBlank()) {
            return properties.getMultiTenant().getDefaultTenantId();
        }
        return actor.tenantId();
    }

    private static String firstUnit(GedActor actor) {
        return actor.unitCodes().isEmpty() ? null : actor.unitCodes().iterator().next();
    }
}
