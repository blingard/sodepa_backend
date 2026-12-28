package com.sodepa.erp.budgetaire.reallocation.presentation.rest;

import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.etat.application.inputs.ExporterListeInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.ListerLignesVersionInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.BudgetRectifieOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.LigneVersionOutput;
import com.sodepa.erp.budgetaire.reallocation.application.usecase.ExporterLignesVersionUseCase;
import com.sodepa.erp.budgetaire.reallocation.application.usecase.ListerLignesVersionUseCase;
import com.sodepa.erp.budgetaire.reallocation.application.usecase.ListerVersionsRectifieesUseCase;
import com.sodepa.erp.utils.PageRecord;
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

/** Versions d'un budget : l'initial et ses rectifications (US-BUD-307, RG-BUD-033). */
@RestController
@RequestMapping("/api/budget/exercices/{annee}/versions")
@RequiredArgsConstructor
@Tag(name = "Budget — versions", description = "Budget initial et versions rectifiées par les réallocations")
public class VersionsBudgetRestController {

    private final ListerVersionsRectifieesUseCase listerVersionsRectifieesUseCase;
    private final ListerLignesVersionUseCase listerLignesVersionUseCase;
    private final ExporterLignesVersionUseCase exporterLignesVersionUseCase;

    @Operation(summary = "Lister les versions d'un budget exécutoire")
    @PreAuthorize("hasAuthority('GET_BUDGET_LIGNE_INFO')")
    @GetMapping
    public List<BudgetRectifieOutput> listerVersions(@PathVariable int annee) {
        return listerVersionsRectifieesUseCase.execute(annee);
    }

    /** Rang 0 pour le budget initial. */
    @Operation(summary = "Lister les crédits des lignes dans une version du budget")
    @PreAuthorize("hasAuthority('GET_BUDGET_LIGNE_INFO')")
    @GetMapping("/{rang}/lignes")
    public PageRecord<LigneVersionOutput> listerLignesVersion(@PathVariable int annee, @PathVariable int rang,
                                                              @RequestParam(defaultValue = "false") boolean modifiees,
                                                              Pageable pageable) {
        return listerLignesVersionUseCase.execute(new ListerLignesVersionInput(annee, rang, modifiees, pageable));
    }

    @Operation(summary = "Exporter une version du budget (XLSX ou PDF)")
    @PreAuthorize("hasAuthority('GET_BUDGET_LIGNE_INFO')")
    @GetMapping("/{rang}/lignes/export")
    public ResponseEntity<byte[]> exporterLignesVersion(@PathVariable int annee, @PathVariable int rang,
                                                        @RequestParam(defaultValue = "false") boolean modifiees,
                                                        @RequestParam(required = false) FormatExport format) {
        return exporterLignesVersionUseCase.execute(new ExporterListeInput<>(
                new ListerLignesVersionInput(annee, rang, modifiees, Pageable.unpaged()), format)).enReponse();
    }
}
