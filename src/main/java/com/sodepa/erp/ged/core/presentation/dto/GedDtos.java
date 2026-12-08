package com.sodepa.erp.ged.core.presentation.dto;

import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.DocumentRetentionDisposition;
import com.sodepa.erp.ged.core.domain.GedAclRight;
import com.sodepa.erp.ged.core.domain.GedAclTargetType;
import com.sodepa.erp.ged.core.domain.GedPrincipalType;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAclEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAuditEvenementEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentLienEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentVersionEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDossierEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedTypeDocumentEntity;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Contrats DTO immuables du noyau GED paramétrable (prévention overposting et fuite de coordonnées S3).
 */
public final class GedDtos {

    private GedDtos() {
    }

    public record UpsertTypeDocumentRequest(
            @Size(max = 60) String code,
            @NotBlank @Size(max = 150) String libelle,
            @NotBlank @Size(max = 60) String famille,
            @NotBlank @Size(max = 120) String patternChrono,
            Map<String, Object> metadataSchema,
            UUID workflowDefId,
            ConfidentialityLevel confidentialiteDefaut,
            @Min(0) @Max(100) Integer duaAnnees,
            DocumentRetentionDisposition sortFinal,
            Boolean signatureRequise,
            Boolean pdfaObligatoire,
            @Size(max = 500) String modeleS3Key,
            Boolean actif
    ) {
    }

    public record TypeDocumentResponse(
            UUID id,
            String code,
            String libelle,
            String famille,
            String patternChrono,
            Map<String, Object> metadataSchema,
            UUID workflowDefId,
            ConfidentialityLevel confidentialiteDefaut,
            int duaAnnees,
            DocumentRetentionDisposition sortFinal,
            boolean signatureRequise,
            boolean pdfaObligatoire,
            boolean actif,
            Instant creeLe,
            Instant modifieLe
    ) {
        public static TypeDocumentResponse from(GedTypeDocumentEntity e) {
            return new TypeDocumentResponse(
                    e.getId(), e.getCode(), e.getLibelle(), e.getFamille(), e.getPatternChrono(),
                    e.getMetadataSchema(), e.getWorkflowDefId(), e.getConfidentialiteDefaut(),
                    e.getDuaAnnees(), e.getSortFinal(), e.isSignatureRequise(), e.isPdfaObligatoire(),
                    e.isActif(), e.getCreeLe(), e.getModifieLe()
            );
        }
    }

    public record CreateDossierRequest(
            UUID parentId,
            @NotBlank @Size(max = 80) String code,
            @NotBlank @Size(max = 200) String nom,
            @Size(max = 50) String uniteProprietaireCode,
            ConfidentialityLevel confidentialiteDefaut,
            Boolean heriteAcl
    ) {
    }

    public record UpdateDossierRequest(
            @Size(max = 200) String nom,
            UUID newParentId,
            Boolean heriteAcl
    ) {
    }

    public record DossierResponse(
            UUID id,
            UUID parentId,
            String code,
            String nom,
            String materializedPath,
            String uniteProprietaireCode,
            ConfidentialityLevel confidentialiteDefaut,
            boolean heriteAcl,
            Instant creeLe
    ) {
        public static DossierResponse from(GedDossierEntity e) {
            return new DossierResponse(
                    e.getId(),
                    e.getParent() != null ? e.getParent().getId() : null,
                    e.getCode(),
                    e.getNom(),
                    e.getMaterializedPath(),
                    e.getUniteProprietaireCode(),
                    e.getConfidentialiteDefaut(),
                    e.isHeriteAcl(),
                    e.getCreeLe()
            );
        }
    }

    public record GrantAclRequest(
            @NotNull GedAclTargetType cibleType,
            @NotNull UUID cibleId,
            @NotNull GedPrincipalType principalType,
            @NotBlank @Size(max = 120) String principalId,
            @NotNull GedAclRight droit,
            boolean deny,
            Instant expireLe
    ) {
    }

    public record AclResponse(
            UUID id,
            GedAclTargetType cibleType,
            UUID cibleId,
            GedPrincipalType principalType,
            String principalId,
            GedAclRight droit,
            boolean deny,
            Instant expireLe,
            String accordePar,
            Instant creeLe
    ) {
        public static AclResponse from(GedAclEntity e) {
            return new AclResponse(
                    e.getId(), e.getCibleType(), e.getCibleId(), e.getPrincipalType(),
                    e.getPrincipalId(), e.getDroit(), e.isDeny(), e.getExpireLe(),
                    e.getAccordePar(), e.getCreeLe()
            );
        }
    }

    public record DocumentResponse(
            UUID id,
            String numeroChrono,
            String publicSlug,
            String titre,
            String description,
            UUID typeDocumentId,
            String typeDocumentCode,
            UUID dossierId,
            String statutCycleVie,
            ConfidentialityLevel niveauConfidentialite,
            Map<String, Object> metadonnees,
            UUID versionCouranteId,
            String uniteEmettriceCode,
            String auteurId,
            Instant publieExterneLe,
            LocalDate dateFinDua,
            boolean legalHold,
            Instant creeLe,
            Instant modifieLe,
            List<UUID> duplicateDocumentIds
    ) {
        public static DocumentResponse from(GedDocumentEntity doc, List<UUID> duplicates) {
            return new DocumentResponse(
                    doc.getId(),
                    doc.getNumeroChrono(),
                    doc.getPublicSlug(),
                    doc.getTitre(),
                    doc.getDescription(),
                    doc.getTypeDocument() != null ? doc.getTypeDocument().getId() : null,
                    doc.getTypeDocument() != null ? doc.getTypeDocument().getCode() : null,
                    doc.getDossier() != null ? doc.getDossier().getId() : null,
                    doc.getStatutCycleVie().name(),
                    doc.getNiveauConfidentialite(),
                    doc.getMetadonnees(),
                    doc.getVersionCouranteId(),
                    doc.getUniteEmettriceCode(),
                    doc.getAuteurId(),
                    doc.getPublieExterneLe(),
                    doc.getDateFinDua(),
                    doc.isLegalHold(),
                    doc.getCreeLe(),
                    doc.getModifieLe(),
                    duplicates == null ? List.of() : duplicates
            );
        }
    }

    public record VersionResponse(
            UUID id,
            UUID documentId,
            int numeroMajeur,
            int numeroMineur,
            String numeroAffiche,
            String nomFichier,
            String mimeType,
            long tailleOctets,
            String sha256Hash,
            boolean estPdfa,
            boolean estSignePades,
            boolean estWormVerrouille,
            String statutOcr,
            String auteurId,
            String commentaireVersion,
            Instant creeLe
    ) {
        public static VersionResponse from(GedDocumentVersionEntity v) {
            return new VersionResponse(
                    v.getId(),
                    v.getDocument() != null ? v.getDocument().getId() : null,
                    v.getNumeroMajeur(),
                    v.getNumeroMineur(),
                    v.getNumeroAffiche(),
                    v.getNomFichier(),
                    v.getMimeType(),
                    v.getTailleOctets(),
                    v.getSha256Hash(),
                    v.isEstPdfa(),
                    v.isEstSignePades(),
                    v.isEstWormVerrouille(),
                    v.getStatutOcr(),
                    v.getAuteurId(),
                    v.getCommentaireVersion(),
                    v.getCreeLe()
            );
        }
    }

    public record AddLinkRequest(
            @NotBlank @Size(max = 60) String typeCible,
            @NotBlank @Size(max = 120) String cibleId,
            @Size(max = 60) String roleLien
    ) {
    }

    public record LinkResponse(
            UUID id,
            UUID documentId,
            String typeCible,
            String cibleId,
            String roleLien,
            Instant creeLe
    ) {
        public static LinkResponse from(GedDocumentLienEntity l) {
            return new LinkResponse(
                    l.getId(),
                    l.getDocument() != null ? l.getDocument().getId() : null,
                    l.getTypeCible(),
                    l.getCibleId(),
                    l.getRoleLien(),
                    l.getCreeLe()
            );
        }
    }

    public record PublishPublicRequest(
            @Size(max = 120) String publicSlug
    ) {
    }

    public record RestoreVersionRequest(
            @Size(max = 500) String commentaire
    ) {
    }

    public record AuditEventResponse(
            UUID id,
            UUID documentId,
            String action,
            String acteurId,
            String adresseIp,
            Map<String, Object> details,
            String hashChainage,
            Instant horodatage
    ) {
        public static AuditEventResponse from(GedAuditEvenementEntity a) {
            return new AuditEventResponse(
                    a.getId(),
                    a.getDocumentId(),
                    a.getAction(),
                    a.getActeurId(),
                    a.getAdresseIp(),
                    a.getDetails(),
                    a.getHashChainage(),
                    a.getHorodatage()
            );
        }
    }
}
