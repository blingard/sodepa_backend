package com.sodepa.erp.budgetaire.projet.presentation.rest;

import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.projet.application.TypeAnnexe;
import com.sodepa.erp.budgetaire.projet.application.inputs.AnnexeInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.CompleterAnnexeInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.ExporterProjetInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.ProjetInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.AnnexesOutput;
import com.sodepa.erp.budgetaire.projet.application.usecase.CompleterAnnexeUseCase;
import com.sodepa.erp.budgetaire.projet.application.usecase.ConsulterAnnexesUseCase;
import com.sodepa.erp.budgetaire.projet.application.usecase.ExporterAnnexesUseCase;
import com.sodepa.erp.budgetaire.projet.application.usecase.JoindreAnnexeUseCase;
import com.sodepa.erp.budgetaire.projet.presentation.requests.CompleterAnnexeRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Annexes du projet de budget (US-BUD-514). */
@RestController
@RequestMapping("/api/budget/campagnes/{annee}/projets/{numero}/annexes")
@RequiredArgsConstructor
@Tag(name = "Budget — annexes", description = "Budgets d'exploitation et d'investissement, opérations en capital, plans de trésorerie et de financement")
public class AnnexesBudgetRestController {

    private final ConsulterAnnexesUseCase consulterAnnexesUseCase;
    private final CompleterAnnexeUseCase completerAnnexeUseCase;
    private final JoindreAnnexeUseCase joindreAnnexeUseCase;
    private final ExporterAnnexesUseCase exporterAnnexesUseCase;

    @Operation(summary = "Consulter les annexes")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @GetMapping
    public AnnexesOutput consulterAnnexes(@PathVariable Integer annee, @PathVariable int numero) {
        return consulterAnnexesUseCase.execute(new ProjetInput(annee, numero));
    }

    @Operation(summary = "Compléter un plan")
    @PreAuthorize("hasAuthority('CONSOLIDER_BUDGET_PROJET')")
    @PutMapping("/{type}")
    public AnnexesOutput completerAnnexe(@PathVariable Integer annee, @PathVariable int numero, @PathVariable TypeAnnexe type,
                                         @Valid @RequestBody CompleterAnnexeRequest request) {
        return completerAnnexeUseCase.execute(new CompleterAnnexeInput(annee, numero, type, request.rangees()));
    }

    @Operation(summary = "Joindre un plan au budget")
    @PreAuthorize("hasAuthority('CONSOLIDER_BUDGET_PROJET')")
    @PostMapping("/{type}/joindre")
    public AnnexesOutput joindreAnnexe(@PathVariable Integer annee, @PathVariable int numero, @PathVariable TypeAnnexe type) {
        return joindreAnnexeUseCase.execute(new AnnexeInput(annee, numero, type));
    }

    @Operation(summary = "Exporter les annexes en Excel ou en PDF")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @GetMapping("/export")
    public ResponseEntity<byte[]> exporterAnnexes(@PathVariable Integer annee, @PathVariable int numero,
                                                  @RequestParam FormatExport format) {
        return exporterAnnexesUseCase.execute(new ExporterProjetInput(annee, numero, format)).enReponse();
    }
}
