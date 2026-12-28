package com.sodepa.erp.budgetaire.programmation.presentation.rest;

import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.programmation.application.inputs.ExporterCampagneInput;
import com.sodepa.erp.budgetaire.programmation.application.inputs.RedigerEvaluationInput;
import com.sodepa.erp.budgetaire.programmation.application.outputs.EvaluationOutput;
import com.sodepa.erp.budgetaire.programmation.application.usecase.ConsulterEvaluationUseCase;
import com.sodepa.erp.budgetaire.programmation.application.usecase.DeposerEvaluationUseCase;
import com.sodepa.erp.budgetaire.programmation.application.usecase.ExporterEvaluationUseCase;
import com.sodepa.erp.budgetaire.programmation.application.usecase.GenererEvaluationUseCase;
import com.sodepa.erp.budgetaire.programmation.application.usecase.RedigerEvaluationUseCase;
import com.sodepa.erp.budgetaire.programmation.presentation.requests.RedigerEvaluationRequest;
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

/** Rapport d'évaluation de l'exécution (US-BUD-504). */
@RestController
@RequestMapping("/api/budget/campagnes/{annee}/evaluation")
@RequiredArgsConstructor
@Tag(name = "Budget — évaluation", description = "Rapport d'évaluation de l'exécution, livrable de l'étape 8")
public class EvaluationRestController {

    private final ConsulterEvaluationUseCase consulterEvaluationUseCase;
    private final GenererEvaluationUseCase genererEvaluationUseCase;
    private final RedigerEvaluationUseCase redigerEvaluationUseCase;
    private final DeposerEvaluationUseCase deposerEvaluationUseCase;
    private final ExporterEvaluationUseCase exporterEvaluationUseCase;

    @Operation(summary = "Consulter le rapport d'évaluation")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @GetMapping
    public EvaluationOutput consulterEvaluation(@PathVariable Integer annee) {
        return consulterEvaluationUseCase.execute(annee);
    }

    @Operation(summary = "Générer le rapport, pré-rempli avec l'exécution de l'exercice en cours")
    @PreAuthorize("hasAuthority('EVALUER_BUDGET_EXECUTION')")
    @PostMapping
    public EvaluationOutput genererEvaluation(@PathVariable Integer annee) {
        return genererEvaluationUseCase.execute(annee);
    }

    @Operation(summary = "Enregistrer la synthèse et des analyses par programme")
    @PreAuthorize("hasAuthority('EVALUER_BUDGET_EXECUTION')")
    @PutMapping
    public EvaluationOutput redigerEvaluation(@PathVariable Integer annee,
                                              @Valid @RequestBody RedigerEvaluationRequest request) {
        return redigerEvaluationUseCase.execute(new RedigerEvaluationInput(annee, request.synthese(),
                request.analyses()));
    }

    @Operation(summary = "Déposer le rapport : ses chiffres sont figés")
    @PreAuthorize("hasAuthority('EVALUER_BUDGET_EXECUTION')")
    @PostMapping("/deposer")
    public EvaluationOutput deposerEvaluation(@PathVariable Integer annee) {
        return deposerEvaluationUseCase.execute(annee);
    }

    @Operation(summary = "Exporter le rapport en Excel ou en PDF")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @GetMapping("/export")
    public ResponseEntity<byte[]> exporterEvaluation(@PathVariable Integer annee, @RequestParam FormatExport format) {
        return exporterEvaluationUseCase.execute(new ExporterCampagneInput(annee, format)).enReponse();
    }
}
