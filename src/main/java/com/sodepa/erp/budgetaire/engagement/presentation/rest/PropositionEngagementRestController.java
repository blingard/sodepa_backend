package com.sodepa.erp.budgetaire.engagement.presentation.rest;

import com.sodepa.erp.budgetaire.engagement.application.outputs.PropositionOutput;
import com.sodepa.erp.budgetaire.engagement.application.usecase.ListerPropositionsUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Dépenses attribuées par les autres modules, à engager (US-BUD-242). */
@RestController
@RequestMapping("/api/budget/engagements/propositions")
@RequiredArgsConstructor
@Tag(name = "Budget — bons d'engagement")
public class PropositionEngagementRestController {

    private final ListerPropositionsUseCase listerPropositionsUseCase;

    @Operation(summary = "Lister les dépenses attribuées à engager")
    @PreAuthorize("hasAuthority('ETABLIR_BUDGET_ENGAGEMENT')")
    @GetMapping
    public List<PropositionOutput> propositions() {
        return listerPropositionsUseCase.execute(null);
    }
}
