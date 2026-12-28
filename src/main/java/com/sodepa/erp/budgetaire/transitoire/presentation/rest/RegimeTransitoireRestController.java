package com.sodepa.erp.budgetaire.transitoire.presentation.rest;

import com.sodepa.erp.budgetaire.transitoire.application.inputs.AutoriserRegimeTransitoireInput;
import com.sodepa.erp.budgetaire.transitoire.application.outputs.RegimeTransitoireOutput;
import com.sodepa.erp.budgetaire.transitoire.application.usecase.AutoriserRegimeTransitoireUseCase;
import com.sodepa.erp.budgetaire.transitoire.application.usecase.ConsulterRegimeTransitoireUseCase;
import com.sodepa.erp.budgetaire.transitoire.application.usecase.LeverRegimeTransitoireUseCase;
import com.sodepa.erp.budgetaire.transitoire.presentation.requests.AutoriserRegimeTransitoireRequest;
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

/** Régime transitoire d'un exercice, avant sa décision exécutoire (US-BUD-223). */
@RestController
@RequestMapping("/api/budget/exercices/{annee}/regime_transitoire")
@RequiredArgsConstructor
@Tag(name = "Budget — régime transitoire", description = "Dépenses obligatoires avant la décision exécutoire")
public class RegimeTransitoireRestController {

    private final AutoriserRegimeTransitoireUseCase autoriserRegimeTransitoireUseCase;
    private final LeverRegimeTransitoireUseCase leverRegimeTransitoireUseCase;
    private final ConsulterRegimeTransitoireUseCase consulterRegimeTransitoireUseCase;

    @Operation(summary = "Consulter le régime transitoire et les plafonds de ses lignes")
    @PreAuthorize("hasAuthority('GET_BUDGET_EXERCICE_INFO')")
    @GetMapping
    public RegimeTransitoireOutput consulter(@PathVariable int annee) {
        return consulterRegimeTransitoireUseCase.execute(annee);
    }

    /** Une nouvelle autorisation remplace la liste des natures de la précédente. */
    @Operation(summary = "Autoriser les dépenses obligatoires avant la décision exécutoire")
    @PreAuthorize("hasAuthority('AUTORISER_BUDGET_REGIME_TRANSITOIRE')")
    @PostMapping
    public RegimeTransitoireOutput autoriser(@PathVariable int annee,
                                             @Valid @RequestBody AutoriserRegimeTransitoireRequest request) {
        return autoriserRegimeTransitoireUseCase.execute(new AutoriserRegimeTransitoireInput(annee,
                request.referenceActe(), request.motif(), request.natures()));
    }

    @Operation(summary = "Lever le régime transitoire")
    @PreAuthorize("hasAuthority('AUTORISER_BUDGET_REGIME_TRANSITOIRE')")
    @PostMapping("/lever")
    public RegimeTransitoireOutput lever(@PathVariable int annee) {
        return leverRegimeTransitoireUseCase.execute(annee);
    }
}
