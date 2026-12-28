package com.sodepa.erp.budgetaire.projet.presentation.rest;

import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.projet.application.inputs.ComparerVersionsInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.ExporterComparaisonInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.ComparaisonOutput;
import com.sodepa.erp.budgetaire.projet.application.outputs.VersionBudgetaireOutput;
import com.sodepa.erp.budgetaire.projet.application.usecase.ComparerVersionsUseCase;
import com.sodepa.erp.budgetaire.projet.application.usecase.ExporterComparaisonUseCase;
import com.sodepa.erp.budgetaire.projet.application.usecase.ListerVersionsComparablesUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Comparaison de deux versions d'un budget (US-BUD-513). */
@RestController
@RequestMapping("/api/budget/campagnes/{annee}/versions")
@RequiredArgsConstructor
@Tag(name = "Budget — versions", description = "Versions d'un budget et leur comparaison")
public class ComparaisonBudgetRestController {

    private final ListerVersionsComparablesUseCase listerVersionsComparablesUseCase;
    private final ComparerVersionsUseCase comparerVersionsUseCase;
    private final ExporterComparaisonUseCase exporterComparaisonUseCase;

    @Operation(summary = "Lister les versions comparables")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @GetMapping
    public List<VersionBudgetaireOutput> listerVersionsBudget(@PathVariable Integer annee) {
        return listerVersionsComparablesUseCase.execute(annee);
    }

    @Operation(summary = "Comparer deux versions, par ligne et par regroupement")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @GetMapping("/comparaison")
    public ComparaisonOutput comparerVersions(@PathVariable Integer annee, @RequestParam String de, @RequestParam String a,
                                              @RequestParam(defaultValue = "false") boolean modifiees,
                                              Pageable pageable) {
        return comparerVersionsUseCase.execute(new ComparerVersionsInput(annee, de, a, modifiees, pageable));
    }

    @Operation(summary = "Exporter une comparaison en Excel ou en PDF")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @GetMapping("/comparaison/export")
    public ResponseEntity<byte[]> exporterComparaison(@PathVariable Integer annee, @RequestParam String de,
                                                       @RequestParam String a, @RequestParam FormatExport format) {
        return exporterComparaisonUseCase.execute(new ExporterComparaisonInput(annee, de, a, format)).enReponse();
    }
}
