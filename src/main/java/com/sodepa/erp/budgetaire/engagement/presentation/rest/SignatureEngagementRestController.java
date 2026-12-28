package com.sodepa.erp.budgetaire.engagement.presentation.rest;

import com.sodepa.erp.budgetaire.depense.presentation.requests.MotifRequest;
import com.sodepa.erp.budgetaire.engagement.application.inputs.MotifEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementOutput;
import com.sodepa.erp.budgetaire.engagement.application.usecase.ListerBonsASignerUseCase;
import com.sodepa.erp.budgetaire.engagement.application.usecase.RefuserEngagementUseCase;
import com.sodepa.erp.budgetaire.engagement.application.usecase.SignerEngagementUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Circuit de signature des bons d'engagement (US-BUD-207 à US-BUD-209). Une
 * seule route sert à toutes les étapes : celle qu'attend le bon dit quel pouvoir
 * il faut en plus.
 */
@RestController
@RequestMapping("/api/budget/engagements")
@RequiredArgsConstructor
@Tag(name = "Budget — signature des engagements", description = "Visa, signature et refus des bons d'engagement")
public class SignatureEngagementRestController {

    private final ListerBonsASignerUseCase listerBonsASignerUseCase;
    private final SignerEngagementUseCase signerEngagementUseCase;
    private final RefuserEngagementUseCase refuserEngagementUseCase;

    @Operation(summary = "Lister les bons à viser ou à signer")
    @PreAuthorize("hasAuthority('TRAITER_BUDGET_ENGAGEMENT')")
    @GetMapping("/a_signer")
    public List<EngagementOutput> aSigner() {
        return listerBonsASignerUseCase.execute(null);
    }

    @Operation(summary = "Viser ou signer un bon d'engagement")
    @PreAuthorize("hasAuthority('TRAITER_BUDGET_ENGAGEMENT')")
    @PostMapping("/{id}/signer")
    public EngagementDetailOutput signer(@PathVariable UUID id) {
        return signerEngagementUseCase.execute(id);
    }

    @Operation(summary = "Refuser un bon d'engagement")
    @PreAuthorize("hasAuthority('TRAITER_BUDGET_ENGAGEMENT')")
    @PostMapping("/{id}/refuser")
    public EngagementDetailOutput refuser(@PathVariable UUID id, @Valid @RequestBody MotifRequest request) {
        return refuserEngagementUseCase.execute(new MotifEngagementInput(id, request.motif()));
    }
}
