package com.sodepa.erp.budgetaire.engagement.presentation.rest;

import com.sodepa.erp.budgetaire.engagement.application.usecase.EditerBonCommandeUseCase;
import com.sodepa.erp.budgetaire.engagement.application.usecase.EditerEngagementUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Édition du bon d'engagement et de son bon de commande (US-BUD-210). */
@RestController
@RequestMapping("/api/budget/engagements")
@RequiredArgsConstructor
@Tag(name = "Budget — bons d'engagement", description = "Établissement, dossier, annulation et édition des bons d'engagement")
public class EditionEngagementRestController {

    private final EditerEngagementUseCase editerEngagementUseCase;
    private final EditerBonCommandeUseCase editerBonCommandeUseCase;

    /** Original archivé si le bon est signé, aperçu marqué « projet » sinon. */
    @Operation(summary = "Éditer un bon d'engagement")
    @PreAuthorize("hasAuthority('GET_BUDGET_ENGAGEMENT_INFO')")
    @GetMapping("/{id}/document")
    public ResponseEntity<byte[]> editer(@PathVariable UUID id) {
        return editerEngagementUseCase.execute(id).enReponse();
    }

    @Operation(summary = "Éditer le bon de commande d'un bon d'engagement")
    @PreAuthorize("hasAuthority('GET_BUDGET_ENGAGEMENT_INFO')")
    @GetMapping("/{id}/bon_commande/document")
    public ResponseEntity<byte[]> editerCommande(@PathVariable UUID id) {
        return editerBonCommandeUseCase.execute(id).enReponse();
    }
}
