package com.sodepa.erp.budgetaire.engagement.presentation.rest;

import com.sodepa.erp.budgetaire.commun.ChangerEtatInput;
import com.sodepa.erp.budgetaire.commun.ChangerEtatRequest;
import com.sodepa.erp.budgetaire.commun.DeciderDemandeInput;
import com.sodepa.erp.budgetaire.commun.DeciderDemandeRequest;
import com.sodepa.erp.budgetaire.commun.DemandeBudgetaireOutput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.AjouterPointControleInput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.PointControleOutput;
import com.sodepa.erp.budgetaire.engagement.application.usecase.AjouterPointControleUseCase;
import com.sodepa.erp.budgetaire.engagement.application.usecase.DeciderPointControleUseCase;
import com.sodepa.erp.budgetaire.engagement.application.usecase.ListerDemandesPointControleUseCase;
import com.sodepa.erp.budgetaire.engagement.application.usecase.ListerPointsControleUseCase;
import com.sodepa.erp.budgetaire.engagement.application.usecase.RetablirPointControleUseCase;
import com.sodepa.erp.budgetaire.engagement.application.usecase.RetirerPointControleUseCase;
import com.sodepa.erp.budgetaire.engagement.presentation.requests.AjouterPointControleRequest;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.utils.PageRecord;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Liste de contrôle a priori (US-BUD-206). Toute écriture répond 202. */
@RestController
@RequestMapping("/api/budget/points-controle")
@RequiredArgsConstructor
@Tag(name = "Budget — liste de contrôle", description = "Points à vérifier avant la signature, par type de dépense")
public class PointControleRestController {

    private final AjouterPointControleUseCase ajouterPointControleUseCase;
    private final RetirerPointControleUseCase retirerPointControleUseCase;
    private final RetablirPointControleUseCase retablirPointControleUseCase;
    private final DeciderPointControleUseCase deciderPointControleUseCase;
    private final ListerDemandesPointControleUseCase listerDemandesPointControleUseCase;
    private final ListerPointsControleUseCase listerPointsControleUseCase;

    @Operation(summary = "Lister les points de contrôle")
    @PreAuthorize("hasAuthority('GET_BUDGET_ENGAGEMENT_INFO')")
    @GetMapping
    public List<PointControleOutput> lister() {
        return listerPointsControleUseCase.execute(null);
    }

    @Operation(summary = "Soumettre l'ajout d'un point de contrôle")
    @PreAuthorize("hasAuthority('INIT_UPDATE_BUDGET_POINT_CONTROLE')")
    @PostMapping("/init_create")
    public ResponseEntity<SubmissionOutput> initAjouter(@Valid @RequestBody AjouterPointControleRequest request) {
        return ResponseEntity.accepted().body(ajouterPointControleUseCase.execute(
                new AjouterPointControleInput(request.typeDepense(), request.libelle())));
    }

    @Operation(summary = "Soumettre le retrait d'un point de contrôle")
    @PreAuthorize("hasAuthority('INIT_UPDATE_BUDGET_POINT_CONTROLE')")
    @PostMapping("/{id}/init_deactivate")
    public ResponseEntity<SubmissionOutput> initRetirer(@PathVariable UUID id, @Valid @RequestBody ChangerEtatRequest request) {
        return ResponseEntity.accepted().body(retirerPointControleUseCase.execute(
                new ChangerEtatInput(id, request.motif())));
    }

    @Operation(summary = "Soumettre le rétablissement d'un point de contrôle")
    @PreAuthorize("hasAuthority('INIT_UPDATE_BUDGET_POINT_CONTROLE')")
    @PostMapping("/{id}/init_reactivate")
    public ResponseEntity<SubmissionOutput> initRetablir(@PathVariable UUID id,
                                                         @Valid @RequestBody(required = false) ChangerEtatRequest request) {
        return ResponseEntity.accepted().body(retablirPointControleUseCase.execute(
                new ChangerEtatInput(id, request == null ? null : request.motif())));
    }

    @Operation(summary = "Valider ou rejeter une demande sur la liste de contrôle")
    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_BUDGET_POINT_CONTROLE')")
    @PostMapping("/validate_or_reject/{requestId}")
    public void decider(@PathVariable UUID requestId, @Valid @RequestBody DeciderDemandeRequest request) {
        deciderPointControleUseCase.execute(new DeciderDemandeInput(requestId, request.decision(), request.notes()));
    }

    @Operation(summary = "Demandes sur la liste de contrôle en attente de décision")
    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_BUDGET_POINT_CONTROLE')")
    @GetMapping("/pending")
    public PageRecord<DemandeBudgetaireOutput<PointControleOutput>> demandesEnAttente(Pageable pageable) {
        return listerDemandesPointControleUseCase.execute(pageable);
    }
}
