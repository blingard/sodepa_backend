package com.sodepa.erp.ged.adapters.sodepa;

import com.sodepa.erp.ged.core.application.GedDossierService.CreateDossierCommand;
import com.sodepa.erp.ged.core.application.GedTypeDocumentService.UpsertTypeDocumentCommand;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.CreateCorrespondantRequest;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.CreateDossierRequest;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.UpsertTypeDocumentRequest;
import com.sodepa.erp.ged.core.presentation.rest.GedSaeRetentionController;
import com.sodepa.erp.share.doublons.VerificationCreation;
import com.sodepa.erp.workflow.application.creation.CreationsSousCircuit;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Routes {@code verifier-creation} des créations du socle GED soumises au
 * circuit : elles sont chez l'hôte, comme les règles qu'elles jouent
 * ({@link SodepaGedReglesCreation}). Aucune n'écrit.
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "GED — vérification des créations", description = "Refus et doublons d'une création GED avant de la demander")
public class SodepaGedVerificationCreationController {

    private final CreationsSousCircuit creations;

    @PostMapping({"/api/ged/dossiers/verifier-creation", "/api/v1/ged/dossiers/verifier-creation"})
    @PreAuthorize("hasAuthority('MANAGE_GED_DOSSIERS')")
    @Operation(summary = "Vérifier la création d'un dossier : code invalide ou déjà pris, parent inconnu")
    public VerificationCreation verifierDossier(@RequestBody CreateDossierRequest req) {
        return creations.verifier(SodepaGedReglesCreation.DOSSIER, new CreateDossierCommand(
                req.parentId(), req.code(), req.nom(), req.uniteProprietaireCode(),
                req.confidentialiteDefaut(), req.heriteAcl(), req.motifDoublon()));
    }

    @PostMapping({"/api/ged/types/verifier-creation", "/api/v1/ged/types/verifier-creation"})
    @PreAuthorize("hasAuthority('ADMIN_GED_TYPES')")
    @Operation(summary = "Vérifier la création d'un type de document : contrôles du socle, code déjà pris")
    public VerificationCreation verifierType(@RequestBody UpsertTypeDocumentRequest req) {
        return creations.verifier(SodepaGedReglesCreation.TYPE_DOCUMENT, new UpsertTypeDocumentCommand(
                req.code(), req.libelle(), req.famille(), req.patternChrono(), req.metadataSchema(),
                req.workflowDefId(), req.confidentialiteDefaut(), req.duaAnnees(), req.sortFinal(),
                req.signatureRequise(), req.pdfaObligatoire(), req.modeleS3Key(), req.actif(), req.motifDoublon()));
    }

    @PostMapping({"/api/ged/courrier/correspondants/verifier-creation", "/api/v1/ged/courrier/correspondants/verifier-creation"})
    @PreAuthorize("hasAuthority('MANAGE_GEC_COURRIER')")
    @Operation(summary = "Vérifier la création d'un correspondant : type inconnu, raison sociale déjà enregistrée")
    public VerificationCreation verifierCorrespondant(@RequestBody CreateCorrespondantRequest req) {
        return creations.verifier(SodepaGedReglesCreation.CORRESPONDANT, req);
    }

    /** Même corps que la proposition ; seule la sélection de documents se contrôle ici. */
    @PostMapping({"/api/ged/sae/bordereaux/proposer/verifier-creation", "/api/v1/ged/sae/bordereaux/proposer/verifier-creation"})
    @PreAuthorize("hasAuthority('DELETE_DOCUMENT_GED')")
    @Operation(summary = "Vérifier une proposition d'élimination : documents inconnus ou déjà proposés")
    public VerificationCreation verifierElimination(@RequestBody GedSaeRetentionController.ProposeEliminationRequest req) {
        return creations.verifier(SodepaGedReglesCreation.ELIMINATION, req.documentIds() != null ? req.documentIds() : List.<UUID>of());
    }
}
