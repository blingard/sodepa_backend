package com.sodepa.erp.ged.core.application;

import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.DocumentRetentionDisposition;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.infrastructure.entities.GedTypeDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedTypeDocumentRepository;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Service d'administration paramétrable des types de documents GED.
 */
@Service
@RequiredArgsConstructor
public class GedTypeDocumentService {

    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Z0-9_]{2,60}$");

    private final GedTypeDocumentRepository typeRepository;
    private final GedMetadataSchemaValidator schemaValidator;
    private final GedChronoService chronoService;
    private final GedIdentityPort identityPort;
    private final GedAuditChainService auditChainService;
    private final GedProperties properties;

    public record UpsertTypeDocumentCommand(
            String code,
            String libelle,
            String famille,
            String patternChrono,
            Map<String, Object> metadataSchema,
            UUID workflowDefId,
            ConfidentialityLevel confidentialiteDefaut,
            Integer duaAnnees,
            DocumentRetentionDisposition sortFinal,
            Boolean signatureRequise,
            Boolean pdfaObligatoire,
            String modeleS3Key,
            Boolean actif,
            String motifDoublon
    ) {
        public UpsertTypeDocumentCommand(String code, String libelle, String famille, String patternChrono,
                                         Map<String, Object> metadataSchema, UUID workflowDefId,
                                         ConfidentialityLevel confidentialiteDefaut, Integer duaAnnees,
                                         DocumentRetentionDisposition sortFinal, Boolean signatureRequise,
                                         Boolean pdfaObligatoire, String modeleS3Key, Boolean actif) {
            this(code, libelle, famille, patternChrono, metadataSchema, workflowDefId, confidentialiteDefaut,
                    duaAnnees, sortFinal, signatureRequise, pdfaObligatoire, modeleS3Key, actif, null);
        }
    }

    /**
     * Contrôle d'une création de type sans rien écrire, pour l'hôte qui
     * vérifie une demande avant de la soumettre : code, libellé, famille,
     * motif de chrono, schéma de métadonnées, DUA.
     *
     * @throws GedValidationException au premier défaut trouvé
     */
    public void controlerCreation(UpsertTypeDocumentCommand cmd) {
        validateCommand(cmd, true);
    }

    @Transactional(readOnly = true)
    public List<GedTypeDocumentEntity> listTypes(boolean includeInactive) {
        identityPort.requirePermission("VIEW_DOCUMENT_GED");
        return includeInactive
                ? typeRepository.findAllByOrderByLibelleAsc()
                : typeRepository.findAllByActifTrueOrderByLibelleAsc();
    }

    @Transactional(readOnly = true)
    public GedTypeDocumentEntity getById(UUID id) {
        identityPort.requirePermission("VIEW_DOCUMENT_GED");
        return typeRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Type de document introuvable."));
    }

    @Transactional
    public GedTypeDocumentEntity createType(UpsertTypeDocumentCommand cmd, String clientIp) {
        identityPort.requirePermission("ADMIN_GED_TYPES");
        GedActor actor = identityPort.requireCurrentActor();
        validateCommand(cmd, true);

        String code = cmd.code().trim().toUpperCase(Locale.ROOT);
        if (typeRepository.existsByCodeIgnoreCase(code)) {
            throw new GedValidationException("Un type de document existe déjà avec le code : " + code);
        }

        String modeleKey = (cmd.modeleS3Key() != null && !cmd.modeleS3Key().isBlank())
                ? GedFileSecurityValidator.sanitizeObjectKey(cmd.modeleS3Key())
                : null;

        GedTypeDocumentEntity entity = GedTypeDocumentEntity.builder()
                .id(UUID.randomUUID())
                .code(code)
                .libelle(cmd.libelle().trim())
                .famille(cmd.famille().trim().toUpperCase(Locale.ROOT))
                .patternChrono(cmd.patternChrono().trim())
                .metadataSchema(cmd.metadataSchema())
                .workflowDefId(cmd.workflowDefId())
                .confidentialiteDefaut(cmd.confidentialiteDefaut() != null
                        ? cmd.confidentialiteDefaut()
                        : ConfidentialityLevel.RESTREINT_UNITE)
                .duaAnnees(cmd.duaAnnees() != null ? cmd.duaAnnees() : 10)
                .sortFinal(cmd.sortFinal() != null
                        ? cmd.sortFinal()
                        : DocumentRetentionDisposition.CONSERVATION_DEFINITIVE)
                .signatureRequise(Boolean.TRUE.equals(cmd.signatureRequise()))
                .pdfaObligatoire(Boolean.TRUE.equals(cmd.pdfaObligatoire()))
                .modeleS3Key(modeleKey)
                .actif(cmd.actif() == null || cmd.actif())
                .creeLe(Instant.now())
                .build();

        GedTypeDocumentEntity saved = typeRepository.save(entity);
        auditChainService.record(
                resolveTenant(actor),
                null,
                null,
                "GED_TYPE_CREATED",
                actor.userId(),
                actor.username(),
                firstUnit(actor),
                ConfidentialityLevel.PUBLIC_INTERNE,
                null,
                false,
                true,
                clientIp,
                Map.of("typeId", saved.getId().toString(), "code", saved.getCode())
        );
        return saved;
    }

    @Transactional
    public GedTypeDocumentEntity updateType(UUID id, UpsertTypeDocumentCommand cmd, String clientIp) {
        identityPort.requirePermission("ADMIN_GED_TYPES");
        GedActor actor = identityPort.requireCurrentActor();
        validateCommand(cmd, false);

        GedTypeDocumentEntity entity = typeRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Type de document introuvable."));

        if (cmd.modeleS3Key() != null && !cmd.modeleS3Key().isBlank()) {
            entity.setModeleS3Key(GedFileSecurityValidator.sanitizeObjectKey(cmd.modeleS3Key()));
        }

        entity.setLibelle(cmd.libelle().trim());
        entity.setFamille(cmd.famille().trim().toUpperCase(Locale.ROOT));
        entity.setPatternChrono(cmd.patternChrono().trim());
        entity.setMetadataSchema(cmd.metadataSchema());
        entity.setWorkflowDefId(cmd.workflowDefId());
        if (cmd.confidentialiteDefaut() != null) {
            entity.setConfidentialiteDefaut(cmd.confidentialiteDefaut());
        }
        if (cmd.duaAnnees() != null) {
            entity.setDuaAnnees(cmd.duaAnnees());
        }
        if (cmd.sortFinal() != null) {
            entity.setSortFinal(cmd.sortFinal());
        }
        if (cmd.signatureRequise() != null) {
            entity.setSignatureRequise(cmd.signatureRequise());
        }
        if (cmd.pdfaObligatoire() != null) {
            entity.setPdfaObligatoire(cmd.pdfaObligatoire());
        }
        if (cmd.actif() != null) {
            entity.setActif(cmd.actif());
        }
        entity.setModifieLe(Instant.now());

        GedTypeDocumentEntity saved = typeRepository.save(entity);
        auditChainService.record(
                resolveTenant(actor),
                null,
                null,
                "GED_TYPE_UPDATED",
                actor.userId(),
                actor.username(),
                firstUnit(actor),
                ConfidentialityLevel.PUBLIC_INTERNE,
                null,
                false,
                true,
                clientIp,
                Map.of("typeId", saved.getId().toString(), "code", saved.getCode())
        );
        return saved;
    }

    private void validateCommand(UpsertTypeDocumentCommand cmd, boolean requireCode) {
        if (cmd == null) {
            throw new GedValidationException("Requête de type documentaire manquante.");
        }
        if (requireCode) {
            if (cmd.code() == null || !CODE_PATTERN.matcher(cmd.code().trim().toUpperCase(Locale.ROOT)).matches()) {
                throw new GedValidationException("Code type invalide (attendu : 2 à 60 caractères A-Z, 0-9, _).");
            }
        }
        if (cmd.libelle() == null || cmd.libelle().isBlank() || cmd.libelle().length() > 150) {
            throw new GedValidationException("Le libellé du type de document est obligatoire (max 150 caractères).");
        }
        if (cmd.famille() == null || cmd.famille().isBlank() || cmd.famille().length() > 60) {
            throw new GedValidationException("La famille du type de document est obligatoire (max 60 caractères).");
        }
        chronoService.validatePattern(cmd.patternChrono());
        schemaValidator.validateSchemaDefinition(cmd.metadataSchema());
        if (cmd.duaAnnees() != null && (cmd.duaAnnees() < 0 || cmd.duaAnnees() > 100)) {
            throw new GedValidationException("La DUA doit être comprise entre 0 et 100 ans.");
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
