package com.sodepa.erp.formation.presentation.rest;

import com.sodepa.erp.formation.application.FormationService;
import com.sodepa.erp.formation.infrastructure.entities.StatutStage;
import com.sodepa.erp.formation.presentation.requests.*;
import com.sodepa.erp.formation.presentation.responses.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Contrôleur REST exposant les points de terminaison pour `FormationRestController`.
 * Permet la gestion sécurisée des opérations de l'ERP SODEPA.
 */
@RestController
@RequestMapping({"/api/formation", "/api/v1/formation"})
@RequiredArgsConstructor
@Tag(name = "Formation du Personnel, Stages & Reclassements SODEPA", description = "Plan de formation annuel N+1, conventions de stage, règle des 2 semaines et reclassement indiciaire")
public class FormationRestController {

    private final FormationService formationService;

    // ==========================================
    // PLANS ANNUELS DE FORMATION
    // ==========================================

    @GetMapping("/plans")
    @PreAuthorize("hasAuthority('VIEW_FORMATION')")
    @Operation(summary = "Lister les plans annuels de formation")
    public ResponseEntity<List<FormationPlanResponse>> listerPlans() {
        return ResponseEntity.ok(formationService.listerPlans());
    }

    /** Contrôle une création de plan sans rien écrire : exercice déjà couvert, doublon certain. */
    @PostMapping("/plans/verifier-creation")
    @PreAuthorize("hasAuthority('MANAGE_FORMATION')")
    @Operation(summary = "Vérifier la création d'un plan de formation avant de la demander")
    public com.sodepa.erp.share.doublons.VerificationCreation verifierCreationPlan(
            @RequestBody CreerPlanFormationRequest request) {
        return formationService.verifierCreationPlan(request);
    }

    @PostMapping("/plans")
    @PreAuthorize("hasAuthority('MANAGE_FORMATION')")
    @Operation(summary = "Créer un nouveau plan de formation pour l'exercice N+1")
    public ResponseEntity<FormationPlanResponse> creerPlan(@Valid @RequestBody CreerPlanFormationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(formationService.creerPlan(request));
    }

    @GetMapping("/plans/{id}")
    @PreAuthorize("hasAuthority('VIEW_FORMATION')")
    @Operation(summary = "Consulter le détail d'un plan de formation et ses actions")
    public ResponseEntity<FormationPlanResponse> obtenirPlan(@PathVariable UUID id) {
        return ResponseEntity.ok(formationService.obtenirPlan(id));
    }

    @PostMapping("/plans/{id}/actions/verifier-creation")
    @PreAuthorize("hasAuthority('MANAGE_FORMATION')")
    @Operation(summary = "Vérifier l'ajout d'une action au plan avant de le demander")
    public com.sodepa.erp.share.doublons.VerificationCreation verifierCreationAction(@PathVariable UUID id, @RequestBody CreerActionFormationRequest request) {
        request.setPlanId(id);
        return formationService.verifierCreationActivite(com.sodepa.erp.formation.infrastructure.adapter.regles.ReglesCreationActivitesFormation.ACTION, request);
    }

    @PostMapping("/plans/{id}/actions")
    @PreAuthorize("hasAuthority('MANAGE_FORMATION')")
    @Operation(summary = "Ajouter une action de formation au plan annuel")
    public ResponseEntity<FormationActionResponse> ajouterAction(
            @PathVariable UUID id,
            @Valid @RequestBody CreerActionFormationRequest request) {
        request.setPlanId(id);
        return ResponseEntity.status(HttpStatus.CREATED).body(formationService.ajouterAction(request));
    }

    @PostMapping("/plans/{id}/viser-sdrh")
    @PreAuthorize("hasAuthority('VISER_PLAN_FORMATION_SDRH')")
    @Operation(summary = "Visa du Sous-Directeur des Ressources Humaines (SDRH)")
    public ResponseEntity<FormationPlanResponse> viserSdrh(@PathVariable UUID id) {
        return ResponseEntity.ok(formationService.viserSdrh(id));
    }

    @PostMapping("/plans/{id}/viser-daf")
    @PreAuthorize("hasAuthority('VISER_PLAN_FORMATION_DAF')")
    @Operation(summary = "Visa du Directeur Administratif et Financier (DAF)")
    public ResponseEntity<FormationPlanResponse> viserDaf(@PathVariable UUID id) {
        return ResponseEntity.ok(formationService.viserDaf(id));
    }

    @PostMapping("/plans/{id}/approuver-dg")
    @PreAuthorize("hasAuthority('APPROUVER_PLAN_FORMATION_DG')")
    @Operation(summary = "Approbation et signature finale par le Directeur Général")
    public ResponseEntity<FormationPlanResponse> approuverDg(@PathVariable UUID id) {
        return ResponseEntity.ok(formationService.approuverDg(id));
    }

    @GetMapping("/inscriptions")
    @PreAuthorize("hasAuthority('VIEW_FORMATION')")
    @Operation(summary = "Lister les inscriptions des agents aux actions de formation (filtres facultatifs : action, agent)")
    public ResponseEntity<List<InscriptionFormationResponse>> listerInscriptions(
            @RequestParam(required = false) UUID actionId,
            @RequestParam(required = false) UUID employeId) {
        return ResponseEntity.ok(formationService.listerInscriptions(actionId, employeId));
    }

    @PostMapping("/inscriptions/verifier-creation")
    @PreAuthorize("hasAuthority('MANAGE_FORMATION')")
    @Operation(summary = "Vérifier une inscription avant de la demander")
    public com.sodepa.erp.share.doublons.VerificationCreation verifierCreationInscription(@RequestBody InscrireEmployeFormationRequest request) {
        return formationService.verifierCreationActivite(com.sodepa.erp.formation.infrastructure.adapter.regles.ReglesCreationActivitesFormation.INSCRIPTION, request);
    }

    @PostMapping("/inscriptions")
    @PreAuthorize("hasAuthority('MANAGE_FORMATION')")
    @Operation(summary = "Inscrire un employé à une action de formation")
    public ResponseEntity<Void> inscrireEmploye(@Valid @RequestBody InscrireEmployeFormationRequest request) {
        formationService.inscrireEmploye(request);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    // ==========================================
    // STAGES ACADÉMIQUES ET PROFESSIONNELS
    // ==========================================

    @GetMapping("/stages")
    @PreAuthorize("hasAuthority('VIEW_FORMATION')")
    @Operation(summary = "Lister les stagiaires de la SODEPA")
    public ResponseEntity<Page<StageResponse>> listerStages(
            @RequestParam(required = false) StatutStage statut,
            @PageableDefault(size = 50) Pageable pageable) {
        return ResponseEntity.ok(formationService.listerStages(statut, pageable));
    }

    @PostMapping("/stages/verifier-creation")
    @PreAuthorize("hasAuthority('MANAGE_FORMATION')")
    @Operation(summary = "Vérifier l'enregistrement d'un stagiaire avant de le demander")
    public com.sodepa.erp.share.doublons.VerificationCreation verifierCreationStagiaire(@RequestBody EnregistrerStagiaireRequest request) {
        return formationService.verifierCreationActivite(com.sodepa.erp.formation.infrastructure.adapter.regles.ReglesCreationActivitesFormation.STAGIAIRE, request);
    }

    @PostMapping("/stages")
    @PreAuthorize("hasAuthority('MANAGE_FORMATION')")
    @Operation(summary = "Enregistrer l'admission d'un stagiaire")
    public ResponseEntity<StageResponse> enregistrerStagiaire(@Valid @RequestBody EnregistrerStagiaireRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(formationService.enregistrerStagiaire(request));
    }

    @PostMapping("/stages/{id}/demander-rallonge")
    @PreAuthorize("hasAuthority('MANAGE_FORMATION')")
    @Operation(summary = "Demande de rallonge de stage (soumise au strict respect de la règle des ≥ 2 semaines)")
    public ResponseEntity<StageResponse> demanderRallonge(
            @PathVariable UUID id,
            @Valid @RequestBody DemanderRallongeStageRequest request) {
        request.setStageId(id);
        return ResponseEntity.ok(formationService.demanderRallongeStage(request));
    }

    @PostMapping("/stages/{id}/valider-rallonge")
    @PreAuthorize("hasAuthority('ACCORDER_RALLONGE_STAGE_DG')")
    @Operation(summary = "Décision de la Direction Générale sur la rallonge de stage")
    public ResponseEntity<StageResponse> validerRallonge(
            @PathVariable UUID id,
            @RequestParam boolean accord,
            @RequestParam(required = false) LocalDate nouvelleDateFin) {
        return ResponseEntity.ok(formationService.validerRallonge(id, accord, nouvelleDateFin));
    }

    @PostMapping("/stages/{id}/cloturer")
    @PreAuthorize("hasAuthority('MANAGE_FORMATION')")
    @Operation(summary = "Notification de fin de stage et remise de l'attestation")
    public ResponseEntity<StageResponse> cloturerStage(@PathVariable UUID id) {
        return ResponseEntity.ok(formationService.cloturerStage(id));
    }

    // ==========================================
    // RECLASSEMENTS INDICIAIRES
    // ==========================================

    @GetMapping("/reclassements")
    @PreAuthorize("hasAuthority('VIEW_FORMATION')")
    @Operation(summary = "Lister les dossiers de reclassement indiciaire post-formation")
    public ResponseEntity<List<FormationReclassementResponse>> listerReclassements() {
        return ResponseEntity.ok(formationService.listerReclassements());
    }

    @PostMapping("/reclassements/verifier-creation")
    @PreAuthorize("hasAuthority('MANAGE_FORMATION')")
    @Operation(summary = "Vérifier une proposition de reclassement avant de la demander")
    public com.sodepa.erp.share.doublons.VerificationCreation verifierCreationReclassement(@RequestBody ProposerReclassementRequest request) {
        return formationService.verifierCreationActivite(com.sodepa.erp.formation.infrastructure.adapter.regles.ReglesCreationActivitesFormation.RECLASSEMENT, request);
    }

    @PostMapping("/reclassements")
    @PreAuthorize("hasAuthority('MANAGE_FORMATION')")
    @Operation(summary = "Proposer un reclassement d'échelon/catégorie (vérifie ancienneté ≥ 5 ans & durée ≥ 18 mois)")
    public ResponseEntity<FormationReclassementResponse> proposerReclassement(
            @Valid @RequestBody ProposerReclassementRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(formationService.proposerReclassement(request));
    }

    @PostMapping("/reclassements/{id}/valider-dg")
    @PreAuthorize("hasAuthority('VALIDER_RECLASSEMENT_DG')")
    @Operation(summary = "Validation finale par le DG et mise à jour automatique de la grille salariale de l'employé")
    public ResponseEntity<FormationReclassementResponse> validerReclassementDg(@PathVariable UUID id) {
        return ResponseEntity.ok(formationService.validerReclassementDg(id));
    }
}
