package com.sodepa.erp.budgetaire.indicateur.presentation.rest;

import com.sodepa.erp.budgetaire.indicateur.application.inputs.IndicateursInput;
import com.sodepa.erp.budgetaire.indicateur.application.inputs.SaisirValeurIndicateurInput;
import com.sodepa.erp.budgetaire.indicateur.application.outputs.IndicateurSuiviOutput;
import com.sodepa.erp.budgetaire.indicateur.application.usecase.ListerIndicateursUseCase;
import com.sodepa.erp.budgetaire.indicateur.application.usecase.SaisirValeurIndicateurUseCase;
import com.sodepa.erp.budgetaire.indicateur.presentation.requests.SaisirValeurIndicateurRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Valeurs atteintes des indicateurs de performance (US-BUD-406). */
@RestController
@RequestMapping("/api/budget/indicateurs")
@RequiredArgsConstructor
@Tag(name = "Budget — indicateurs", description = "Valeurs atteintes des indicateurs du plan de performance")
public class IndicateurRestController {

    private final ListerIndicateursUseCase listerIndicateursUseCase;
    private final SaisirValeurIndicateurUseCase saisirValeurIndicateurUseCase;

    @Operation(summary = "Lister les indicateurs et leurs valeurs à la fin d'un trimestre")
    @PreAuthorize("hasAuthority('GET_BUDGET_RAPPORT_INFO')")
    @GetMapping
    public List<IndicateurSuiviOutput> listerIndicateurs(@RequestParam Integer annee, @RequestParam Integer trimestre) {
        return listerIndicateursUseCase.execute(new IndicateursInput(annee, trimestre));
    }

    @Operation(summary = "Saisir la valeur atteinte d'un indicateur")
    @PreAuthorize("hasAuthority('SAISIR_BUDGET_INDICATEUR')")
    @PostMapping("/valeurs")
    public IndicateurSuiviOutput saisirValeur(@Valid @RequestBody SaisirValeurIndicateurRequest request) {
        return saisirValeurIndicateurUseCase.execute(new SaisirValeurIndicateurInput(request.annee(),
                request.trimestre(), request.elementId(), request.indicateur(), request.valeur(), request.commentaire()));
    }
}
