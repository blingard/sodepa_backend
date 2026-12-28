package com.sodepa.erp.budgetaire.situation.presentation.rest;

import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import com.sodepa.erp.budgetaire.situation.application.AxeSituation;
import com.sodepa.erp.budgetaire.situation.application.inputs.ExporterSituationInput;
import com.sodepa.erp.budgetaire.situation.application.inputs.SituationInput;
import com.sodepa.erp.budgetaire.situation.application.outputs.SituationOutput;
import com.sodepa.erp.budgetaire.situation.application.usecase.ConsulterSituationUseCase;
import com.sodepa.erp.budgetaire.situation.application.usecase.ExporterSituationUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Budget par axe et situation d'exécution (US-BUD-110, US-BUD-224). Aucune logique ici. */
@RestController
@RequestMapping("/api/budget/situation")
@RequiredArgsConstructor
@Tag(name = "Budget — situation d'exécution", description = "Budget par axe, montants consommés et taux")
public class SituationBudgetaireRestController {

    private final ConsulterSituationUseCase consulterSituationUseCase;
    private final ExporterSituationUseCase exporterSituationUseCase;

    /** Montants et taux de l'exercice, regroupés selon l'axe ; l'axe PROGRAMME rend l'arbre jusqu'à la tâche. */
    @Operation(summary = "Situation d'exécution d'un exercice par axe")
    @PreAuthorize("hasAuthority('GET_BUDGET_LIGNE_INFO')")
    @GetMapping
    public SituationOutput consulter(@RequestParam(required = false) UUID exerciceId,
                                     @RequestParam(required = false) AxeSituation axe,
                                     @RequestParam(required = false) UUID structureId,
                                     @RequestParam(required = false) UUID elementId,
                                     @RequestParam(required = false) UUID natureId,
                                     @RequestParam(required = false) UUID sourceId,
                                     @RequestParam(required = false) SectionBudgetaire section) {
        return consulterSituationUseCase.execute(
                new SituationInput(exerciceId, axe, structureId, elementId, natureId, sourceId, section));
    }

    /** La même situation en pièce jointe, Excel ou PDF, avec les mêmes filtres et le même périmètre. */
    @Operation(summary = "Exporter la situation d'exécution (XLSX ou PDF)")
    @PreAuthorize("hasAuthority('GET_BUDGET_LIGNE_INFO')")
    @GetMapping("/export")
    public ResponseEntity<byte[]> exporter(@RequestParam(required = false) UUID exerciceId,
                                           @RequestParam(required = false) AxeSituation axe,
                                           @RequestParam(required = false) UUID structureId,
                                           @RequestParam(required = false) UUID elementId,
                                           @RequestParam(required = false) UUID natureId,
                                           @RequestParam(required = false) UUID sourceId,
                                           @RequestParam(required = false) SectionBudgetaire section,
                                           @RequestParam(required = false) FormatExport format) {
        return exporterSituationUseCase.execute(new ExporterSituationInput(
                new SituationInput(exerciceId, axe, structureId, elementId, natureId, sourceId, section), format))
                .enReponse();
    }
}
