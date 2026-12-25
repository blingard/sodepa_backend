package com.sodepa.erp.ged.core.application;

import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDossierEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDossierRepository;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Service de gestion du plan de classement hiérarchique GED ({@code materialized_path}).
 */
@Service
@RequiredArgsConstructor
public class GedDossierService {

    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Z0-9_-]{2,80}$");

    private final GedDossierRepository dossierRepository;
    private final GedIdentityPort identityPort;
    private final GedAuditChainService auditChainService;
    private final GedProperties properties;

    /**
     * @param motifDoublon motif d'une création maintenue malgré un dossier
     *                     ressemblant, signalé par l'hôte ; le socle ne s'en sert pas
     */
    public record CreateDossierCommand(
            UUID parentId,
            String code,
            String nom,
            String uniteProprietaireCode,
            ConfidentialityLevel confidentialiteDefaut,
            Boolean heriteAcl,
            String motifDoublon
    ) {
        public CreateDossierCommand(UUID parentId, String code, String nom, String uniteProprietaireCode,
                                    ConfidentialityLevel confidentialiteDefaut, Boolean heriteAcl) {
            this(parentId, code, nom, uniteProprietaireCode, confidentialiteDefaut, heriteAcl, null);
        }
    }

    @Transactional(readOnly = true)
    public List<GedDossierEntity> listTree() {
        identityPort.requirePermission("VIEW_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        return dossierRepository.findByTenantIdOrderByMaterializedPathAsc(resolveTenant(actor));
    }

    @Transactional(readOnly = true)
    public GedDossierEntity getById(UUID id) {
        identityPort.requirePermission("VIEW_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        return dossierRepository.findByTenantIdAndId(resolveTenant(actor), id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Dossier GED introuvable."));
    }

    @Transactional(readOnly = true)
    public List<GedDossierEntity> getAncestorChain(String tenantId, GedDossierEntity leaf) {
        if (leaf == null) {
            return List.of();
        }
        List<GedDossierEntity> chain = new ArrayList<>();
        Set<UUID> visited = new HashSet<>();
        GedDossierEntity current = leaf;
        while (current != null && visited.add(current.getId())) {
            chain.add(0, current);
            current = current.getParent() != null
                    ? dossierRepository.findByTenantIdAndId(tenantId, current.getParent().getId()).orElse(null)
                    : null;
        }
        return List.copyOf(chain);
    }

    @Transactional
    public GedDossierEntity createDossier(CreateDossierCommand cmd, String clientIp) {
        identityPort.requirePermission("MANAGE_GED_DOSSIERS");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);

        if (cmd == null) {
            throw new GedValidationException("Données du dossier manquantes.");
        }
        if (cmd.code() == null || !CODE_PATTERN.matcher(cmd.code().trim().toUpperCase(Locale.ROOT)).matches()) {
            throw new GedValidationException("Code dossier invalide (2 à 80 caractères A-Z, 0-9, _, -).");
        }
        if (cmd.nom() == null || cmd.nom().isBlank() || cmd.nom().length() > 200) {
            throw new GedValidationException("Le nom du dossier est obligatoire (max 200 caractères).");
        }
        String code = cmd.code().trim().toUpperCase(Locale.ROOT);
        if (dossierRepository.existsByTenantIdAndCodeIgnoreCase(tenantId, code)) {
            throw new GedValidationException("Un dossier existe déjà avec le code : " + code);
        }

        GedDossierEntity parent = null;
        String materializedPath = "/" + code + "/";
        if (cmd.parentId() != null) {
            parent = dossierRepository.findByTenantIdAndId(tenantId, cmd.parentId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Dossier parent introuvable."));
            materializedPath = parent.getMaterializedPath() + code + "/";
            if (materializedPath.length() > 1000) {
                throw new GedValidationException("Profondeur maximale de l'arborescence GED dépassée.");
            }
        }

        GedDossierEntity entity = GedDossierEntity.builder()
                .id(UUID.randomUUID())
                .tenantId(tenantId)
                .parent(parent)
                .code(code)
                .nom(cmd.nom().trim())
                .materializedPath(materializedPath)
                .uniteProprietaireCode(cmd.uniteProprietaireCode() != null && !cmd.uniteProprietaireCode().isBlank()
                        ? cmd.uniteProprietaireCode().trim().toUpperCase(Locale.ROOT)
                        : null)
                .confidentialiteDefaut(cmd.confidentialiteDefaut() != null
                        ? cmd.confidentialiteDefaut()
                        : ConfidentialityLevel.RESTREINT_UNITE)
                .heriteAcl(cmd.heriteAcl() == null || cmd.heriteAcl())
                .creeLe(Instant.now())
                .build();

        GedDossierEntity saved = dossierRepository.save(entity);
        auditChainService.record(
                tenantId,
                null,
                null,
                "GED_DOSSIER_CREATED",
                actor.userId(),
                actor.username(),
                firstUnit(actor),
                saved.getConfidentialiteDefaut(),
                null,
                false,
                true,
                clientIp,
                Map.of("dossierId", saved.getId().toString(), "path", saved.getMaterializedPath())
        );
        return saved;
    }

    @Transactional
    public GedDossierEntity updateDossier(UUID id, String nom, UUID newParentId, Boolean heriteAcl, String clientIp) {
        identityPort.requirePermission("MANAGE_GED_DOSSIERS");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);

        GedDossierEntity folder = dossierRepository.findByTenantIdAndId(tenantId, id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Dossier GED introuvable."));

        if (nom != null && !nom.isBlank()) {
            if (nom.length() > 200) {
                throw new GedValidationException("Nom de dossier trop long (max 200 caractères).");
            }
            folder.setNom(nom.trim());
        }
        if (heriteAcl != null) {
            folder.setHeriteAcl(heriteAcl);
        }

        String oldPath = folder.getMaterializedPath();
        if (newParentId != null) {
            if (newParentId.equals(folder.getId())) {
                throw new GedValidationException("Un dossier ne peut pas être son propre parent.");
            }
            GedDossierEntity newParent = dossierRepository.findByTenantIdAndId(tenantId, newParentId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Nouveau dossier parent introuvable."));
            if (newParent.getMaterializedPath().startsWith(oldPath)) {
                throw new GedValidationException("Déplacement circulaire interdit vers un sous-dossier.");
            }
            String newPath = newParent.getMaterializedPath() + folder.getCode() + "/";
            if (newPath.length() > 1000) {
                throw new GedValidationException("Profondeur maximale de l'arborescence GED dépassée.");
            }
            folder.setParent(newParent);
            folder.setMaterializedPath(newPath);
            relocateDescendants(tenantId, oldPath, newPath, folder.getId());
        }

        GedDossierEntity saved = dossierRepository.save(folder);
        auditChainService.record(
                tenantId,
                null,
                null,
                "GED_DOSSIER_UPDATED",
                actor.userId(),
                actor.username(),
                firstUnit(actor),
                saved.getConfidentialiteDefaut(),
                null,
                false,
                true,
                clientIp,
                Map.of("dossierId", saved.getId().toString(), "path", saved.getMaterializedPath())
        );
        return saved;
    }

    private void relocateDescendants(String tenantId, String oldPrefix, String newPrefix, UUID movedId) {
        if (oldPrefix.equals(newPrefix)) {
            return;
        }
        List<GedDossierEntity> descendants = dossierRepository
                .findByTenantIdAndMaterializedPathStartingWithOrderByMaterializedPathAsc(tenantId, oldPrefix);
        for (GedDossierEntity child : descendants) {
            if (child.getId().equals(movedId)) {
                continue;
            }
            String suffix = child.getMaterializedPath().substring(oldPrefix.length());
            String updatedPath = newPrefix + suffix;
            if (updatedPath.length() > 1000) {
                throw new GedValidationException("Profondeur maximale dépassée pour le sous-dossier " + child.getCode());
            }
            child.setMaterializedPath(updatedPath);
            dossierRepository.save(child);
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
