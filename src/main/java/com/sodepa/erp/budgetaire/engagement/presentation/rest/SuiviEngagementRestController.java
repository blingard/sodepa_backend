package com.sodepa.erp.budgetaire.engagement.presentation.rest;

import com.sodepa.erp.budgetaire.depense.presentation.requests.ImputationRequest;
import com.sodepa.erp.budgetaire.depense.presentation.requests.MotifRequest;
import com.sodepa.erp.budgetaire.engagement.application.inputs.MotifEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.ReduireEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.engagement.application.usecase.AnnulerEngagementUseCase;
import com.sodepa.erp.budgetaire.engagement.application.usecase.ReduireEngagementUseCase;
import com.sodepa.erp.budgetaire.engagement.presentation.requests.ReduireEngagementRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Annulation et réduction des bons d'engagement (US-BUD-213). */
@RestController
@RequestMapping("/api/budget/engagements")
@RequiredArgsConstructor
@Tag(name = "Budget — bons d'engagement", description = "Établissement, dossier, annulation et édition des bons d'engagement")
public class SuiviEngagementRestController {

    private final AnnulerEngagementUseCase annulerEngagementUseCase;
    private final ReduireEngagementUseCase reduireEngagementUseCase;

    @Operation(summary = "Annuler un bon d'engagement")
    @PreAuthorize("hasAuthority('ANNULER_BUDGET_ENGAGEMENT')")
    @PostMapping("/{id}/annuler")
    public EngagementDetailOutput annuler(@PathVariable UUID id, @Valid @RequestBody MotifRequest request) {
        return annulerEngagementUseCase.execute(new MotifEngagementInput(id, request.motif()));
    }

    @Operation(summary = "Réduire un bon d'engagement signé")
    @PreAuthorize("hasAuthority('ANNULER_BUDGET_ENGAGEMENT')")
    @PostMapping("/{id}/reduire")
    public EngagementDetailOutput reduire(@PathVariable UUID id, @Valid @RequestBody ReduireEngagementRequest request) {
        return reduireEngagementUseCase.execute(new ReduireEngagementInput(id,
                ImputationRequest.versImputations(request.imputations()), request.motif()));
    }
}
