package com.sodepa.erp.workflow.presentation.rest;

import com.sodepa.erp.workflow.application.SupervisionInstancesService;
import com.sodepa.erp.workflow.infrastructure.entities.StatutWorkflowInstance;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDomaine;
import com.sodepa.erp.workflow.presentation.requests.MotifRequest;
import com.sodepa.erp.workflow.presentation.responses.SyntheseInstancesResponse;
import com.sodepa.erp.workflow.presentation.responses.WorkflowInstanceResponse;
import com.sodepa.erp.workflow.presentation.responses.WorkflowInstanceResumeResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Supervision des instances de circuit : liste de tous les dossiers, leurs
 * compteurs, suspension et reprise. Le détail d'un dossier reste
 * {@code GET /api/workflows/instances/{id}} ({@link WorkflowRestController}).
 */
@RestController
@RequestMapping({"/api/workflows/instances", "/api/v1/workflows/instances"})
@RequiredArgsConstructor
@Tag(name = "Moteur de Workflow & Circuits de Validation", description = "Gestion des instances de validation multi-étapes et tâches des agents SODEPA")
public class SupervisionInstancesRestController {

    private final SupervisionInstancesService supervision;

    /**
     * Tous les dossiers, page par page, filtrés par la base.
     *
     * @param statut       statut du dossier ; absent = tous
     * @param domaine      domaine du circuit ; absent = tous
     * @param definitionId circuit, toutes versions confondues
     * @param recherche    circuit, étape, objet, unité ou demandeur
     * @param du           premier jour d'initiation (AAAA-MM-JJ), inclus
     * @param au           dernier jour d'initiation (AAAA-MM-JJ), inclus
     * @param essais       inclure les instances d'essai des circuits
     */
    @GetMapping
    @PreAuthorize("hasAuthority('WORKFLOW_SUPERVISION')")
    @Operation(summary = "Lister, page par page, toutes les instances de circuit")
    public ResponseEntity<Page<WorkflowInstanceResumeResponse>> lister(
            @RequestParam(required = false) StatutWorkflowInstance statut,
            @RequestParam(required = false) WorkflowDomaine domaine,
            @RequestParam(required = false) UUID definitionId,
            @RequestParam(required = false) String recherche,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au,
            @RequestParam(defaultValue = "false") boolean essais,
            @PageableDefault(size = 20, sort = "dateInitiation", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(supervision.lister(
                new SupervisionInstancesService.Filtre(statut, domaine, definitionId, recherche, du, au, essais), pageable));
    }

    /** Compteurs par statut, et dossiers en cours en retard. */
    @GetMapping("/synthese")
    @PreAuthorize("hasAuthority('WORKFLOW_SUPERVISION')")
    @Operation(summary = "Compter les instances par statut")
    public ResponseEntity<SyntheseInstancesResponse> synthese(@RequestParam(defaultValue = "false") boolean essais) {
        return ResponseEntity.ok(supervision.synthese(essais));
    }

    /** Met un dossier en cours en pause ; le motif est exigé et versé à son historique. */
    @PatchMapping("/{id}/suspension")
    @PreAuthorize("hasAuthority('WORKFLOW_INSTANCE_SUSPENDRE')")
    @Operation(summary = "Suspendre une instance en cours")
    public ResponseEntity<WorkflowInstanceResponse> suspendre(@PathVariable UUID id, @Valid @RequestBody MotifRequest request) {
        return ResponseEntity.ok(supervision.suspendre(id, request.motif()));
    }

    /** Reprend un dossier suspendu ; ses tâches en attente redeviennent décidables. */
    @PatchMapping("/{id}/reprise")
    @PreAuthorize("hasAuthority('WORKFLOW_INSTANCE_SUSPENDRE')")
    @Operation(summary = "Reprendre une instance suspendue")
    public ResponseEntity<WorkflowInstanceResponse> reprendre(
            @PathVariable UUID id, @Valid @RequestBody(required = false) MotifRequest request) {
        return ResponseEntity.ok(supervision.reprendre(id, request != null ? request.motif() : null));
    }
}
