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
import com.sodepa.erp.ged.core.infrastructure.entities.GedVerrouEntity;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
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
            Boolean actif,
            @Size(max = 1000) String motifDoublon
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
            boolean hasModele,
            boolean actif,
            Instant creeLe,
            Instant modifieLe
    ) {
        public static TypeDocumentResponse from(GedTypeDocumentEntity e) {
            boolean hasModele = e.getModeleS3Key() != null && !e.getModeleS3Key().isBlank();
            return new TypeDocumentResponse(
                    e.getId(), e.getCode(), e.getLibelle(), e.getFamille(), e.getPatternChrono(),
                    e.getMetadataSchema(), e.getWorkflowDefId(), e.getConfidentialiteDefaut(),
                    e.getDuaAnnees(), e.getSortFinal(), e.isSignatureRequise(), e.isPdfaObligatoire(),
                    hasModele, e.isActif(), e.getCreeLe(), e.getModifieLe()
            );
        }
    }

    public record CreateDossierRequest(
            UUID parentId,
            @NotBlank @Size(max = 80) String code,
            @NotBlank @Size(max = 200) String nom,
            @Size(max = 50) String uniteProprietaireCode,
            ConfidentialityLevel confidentialiteDefaut,
            Boolean heriteAcl,
            @Size(max = 1000) String motifDoublon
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
            UUID workflowInstanceId,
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
                    doc.getWorkflowInstanceId(),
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
            String codeVerification,
            String signataireNom,
            Instant signeLe,
            String signatureCertificatSujet,
            String signatureEmpreinteSha256,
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
                    v.getCodeVerification(),
                    v.getSignataireNom(),
                    v.getSigneLe(),
                    v.getSignatureCertificatSujet(),
                    v.getSignatureEmpreinteSha256(),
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

    public record LockStatusResponse(
            boolean locked,
            UUID documentId,
            String lockToken,
            String detenteurId,
            String detenteurNom,
            Instant acquisLe,
            Instant expireLe,
            boolean ownedByCurrentUser
    ) {
        public static LockStatusResponse unlocked(UUID documentId) {
            return new LockStatusResponse(false, documentId, null, null, null, null, null, false);
        }

        public static LockStatusResponse from(GedVerrouEntity lock, String currentUserId) {
            if (lock == null) {
                return unlocked(null);
            }
            boolean owned = currentUserId != null && currentUserId.equals(lock.getDetenteurId());
            // Ne jamais divulguer le lockToken actif à un tiers.
            return new LockStatusResponse(
                    true,
                    lock.getDocumentId(),
                    owned ? lock.getLockToken() : null,
                    lock.getDetenteurId(),
                    lock.getDetenteurNom(),
                    lock.getAcquisLe(),
                    lock.getExpireLe(),
                    owned
            );
        }
    }

    public record CollaboraSessionRequest(
            @Size(max = 10) String mode
    ) {
    }

    /**
     * Paramètres de session Collabora Online (`accessTokenTtlMs` = expiration Unix en ms selon MS-WOPI).
     */
    public record CollaboraSessionResponse(
            UUID documentId,
            String modeEffectif,
            String readOnlyReason,
            String actionUrl,
            String accessToken,
            long accessTokenTtlMs,
            String lockToken,
            Instant lockExpireLe,
            String watermarkText,
            LockStatusResponse activeLock
    ) {
    }

    public record HeartbeatLockRequest(
            @Size(max = 120) String lockToken
    ) {
    }

    public record CheckInRequest(
            @Size(max = 120) String lockToken,
            @Size(max = 500) String commentaire
    ) {
    }

    public record ForceUnlockRequest(
            @NotBlank @Size(min = 5, max = 500) String motif
    ) {
    }

    /** Poste au nom duquel l'utilisateur peut émettre un document. */
    public record PosteEmetteurResponse(String posteCode, String posteIntitule, String uniteCode, String uniteIntitule) {
    }

    public record CreateFromTemplateRequest(
            UUID typeDocumentId,
            @Size(max = 60) String typeDocumentCode,
            UUID dossierId,
            @NotBlank @Size(max = 300) String titre,
            @Size(max = 2000) String description,
            /* Poste occupé au nom duquel le document est émis ; il en donne l'unité et le signataire. */
            @Size(max = 50) String posteEmetteurCode,
            /* Poste qui signe, n'importe quel poste ouvert ; celui de l'émetteur à défaut. */
            @Size(max = 50) String posteSignataireCode,
            ConfidentialityLevel niveauConfidentialite,
            Map<String, Object> metadonnees,
            @Size(max = 60) String typeCibleLien,
            @Size(max = 120) String cibleIdLien,
            @Size(max = 60) String roleLien
    ) {
    }

    // ─── Lot 3 : Cycle de vie, Workflow DOCUMENT_GED, PAdES, WORM & Parapheur ─

    public record SubmitValidationRequest(
            UUID workflowDefIdOverride,
            @Size(max = 500) String commentaire
    ) {
    }

    public record ValidationDecisionRequest(
            boolean approved,
            @Size(max = 500) String motif
    ) {
    }

    public record SignDocumentRequest(
            @Size(max = 200) String raison,
            @Size(max = 120) String lieu,
            Boolean archiverImmediatement
    ) {
    }

    public record BatchSignRequest(
            @NotEmpty @Size(min = 1, max = 50) List<UUID> documentIds,
            @Size(max = 200) String raison,
            @Size(max = 120) String lieu,
            Boolean archiverImmediatement
    ) {
    }

    public record BatchSignItemResponse(
            UUID documentId,
            String numeroChrono,
            boolean succes,
            String statutCycleVie,
            String versionAffiche,
            String codeVerification,
            String message
    ) {
    }

    public record BatchSignResponse(
            int total,
            int succesCount,
            int echecCount,
            List<BatchSignItemResponse> resultats
    ) {
    }

    public record RejectSignatureRequest(
            @NotBlank @Size(min = 5, max = 500) String motif
    ) {
    }

    public record ArchiveWormRequest(
            @Size(max = 500) String commentaire
    ) {
    }

    public record MarkObsoleteRequest(
            @NotBlank @Size(min = 5, max = 500) String motif
    ) {
    }

    public record ParapheurItemResponse(
            DocumentResponse document,
            VersionResponse versionCourante,
            boolean canSign
    ) {
    }

    public record SignatureIntegrityResponse(
            UUID documentId,
            UUID versionId,
            String numeroAffiche,
            boolean estSignePades,
            boolean estPdfa,
            boolean estWormVerrouille,
            boolean sha256Intact,
            boolean signatureCryptographiqueValide,
            String sha256Attendu,
            String sha256Calcule,
            String codeVerification,
            String signataireNom,
            Instant signeLe,
            String certificatSujet,
            String message
    ) {
    }

    public record PublicVerifyCertificateResponse(
            boolean valide,
            boolean integriteCryptographiqueVerifiee,
            boolean estWormVerrouille,
            boolean estPdfa,
            String codeVerification,
            String numeroChrono,
            String typeDocumentCode,
            String typeDocumentLibelle,
            String statutCycleVie,
            String versionAffiche,
            String signataireNom,
            Instant signeLe,
            String certificatSujet,
            String empreinteSha256,
            String titre,
            String publicSlug,
            String message
    ) {
    }
}
