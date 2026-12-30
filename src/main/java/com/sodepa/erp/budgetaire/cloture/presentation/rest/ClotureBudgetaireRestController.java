package com.sodepa.erp.budgetaire.cloture.presentation.rest;

import com.sodepa.erp.budgetaire.cloture.application.inputs.DeciderReportsInput;
import com.sodepa.erp.budgetaire.cloture.application.inputs.DesignerLigneInput;
import com.sodepa.erp.budgetaire.cloture.application.inputs.ExporterClotureInput;
import com.sodepa.erp.budgetaire.cloture.application.inputs.ListerRestesInput;
import com.sodepa.erp.budgetaire.cloture.application.inputs.ProposerReportsInput;
import com.sodepa.erp.budgetaire.cloture.application.inputs.RefuserClotureInput;
import com.sodepa.erp.budgetaire.cloture.application.outputs.ClotureOutput;
import com.sodepa.erp.budgetaire.cloture.application.outputs.ReportOutput;
import com.sodepa.erp.budgetaire.cloture.application.outputs.ResteOutput;
import com.sodepa.erp.budgetaire.cloture.application.usecase.ConsulterClotureUseCase;
import com.sodepa.erp.budgetaire.cloture.application.usecase.DeciderReportsUseCase;
import com.sodepa.erp.budgetaire.cloture.application.usecase.DemanderClotureUseCase;
import com.sodepa.erp.budgetaire.cloture.application.usecase.DesignerLigneReportUseCase;
import com.sodepa.erp.budgetaire.cloture.application.usecase.ExporterClotureUseCase;
import com.sodepa.erp.budgetaire.cloture.application.usecase.ListerRestesUseCase;
import com.sodepa.erp.budgetaire.cloture.application.usecase.ProposerReportsUseCase;
import com.sodepa.erp.budgetaire.cloture.application.usecase.RefuserClotureUseCase;
import com.sodepa.erp.budgetaire.cloture.application.usecase.ValiderClotureUseCase;
import com.sodepa.erp.budgetaire.cloture.presentation.requests.DeciderReportsRequest;
import com.sodepa.erp.budgetaire.cloture.presentation.requests.DesignerLigneRequest;
import com.sodepa.erp.budgetaire.cloture.presentation.requests.ProposerReportsRequest;
import com.sodepa.erp.budgetaire.cloture.presentation.requests.RefuserClotureRequest;
import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.utils.PageRecord;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Clôture d'un exercice et report de ses restes (US-BUD-407, US-BUD-408). */
@RestController
@RequestMapping("/api/budget/exercices/{annee}/cloture")
@RequiredArgsConstructor
@Tag(name = "Budget — clôture", description = "État des restes, reports et clôture d'un exercice")
public class ClotureBudgetaireRestController {

    private final ConsulterClotureUseCase consulterClotureUseCase;
    private final ListerRestesUseCase listerRestesUseCase;
    private final ExporterClotureUseCase exporterClotureUseCase;
    private final DemanderClotureUseCase demanderClotureUseCase;
    private final ValiderClotureUseCase validerClotureUseCase;
    private final RefuserClotureUseCase refuserClotureUseCase;
    private final ProposerReportsUseCase proposerReportsUseCase;
    private final DesignerLigneReportUseCase designerLigneReportUseCase;
    private final DeciderReportsUseCase deciderReportsUseCase;

    @Operation(summary = "Consulter les reports et l'avancement de la clôture")
    @PreAuthorize("hasAuthority('GET_BUDGET_RAPPORT_INFO')")
    @GetMapping
    public ClotureOutput etatCloture(@PathVariable Integer annee) {
        return consulterClotureUseCase.execute(annee);
    }

    @Operation(summary = "Lister les restes de l'exercice, à traiter d'abord")
    @PreAuthorize("hasAuthority('GET_BUDGET_RAPPORT_INFO')")
    @GetMapping("/restes")
    public PageRecord<ResteOutput> listerRestes(@PathVariable Integer annee,
                                                @RequestParam(defaultValue = "0") @Min(0) int page,
                                                @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return listerRestesUseCase.execute(new ListerRestesInput(annee, PageRequest.of(page, size)));
    }

    @Operation(summary = "Exporter l'état des restes en Excel ou en PDF")
    @PreAuthorize("hasAuthority('GET_BUDGET_RAPPORT_INFO')")
    @GetMapping("/export")
    public ResponseEntity<byte[]> exporterCloture(@PathVariable Integer annee, @RequestParam FormatExport format) {
        return exporterClotureUseCase.execute(new ExporterClotureInput(annee, format)).enReponse();
    }

    /** Refusée en 409, avec la liste des restes, tant que l'un d'eux n'est pas traité. */
    @Operation(summary = "Demander la clôture de l'exercice")
    @PreAuthorize("hasAuthority('PREPARER_BUDGET_CLOTURE')")
    @PostMapping("/demander")
    public ClotureOutput demanderCloture(@PathVariable Integer annee) {
        return demanderClotureUseCase.execute(annee);
    }

    /** Par une autre personne que celle qui l'a demandée ; l'exercice n'accepte ensuite plus d'opération. */
    @Operation(summary = "Valider la clôture de l'exercice")
    @PreAuthorize("hasAuthority('CLORE_BUDGET_EXERCICE')")
    @PostMapping("/valider")
    public ClotureOutput validerCloture(@PathVariable Integer annee) {
        return validerClotureUseCase.execute(annee);
    }

    @Operation(summary = "Refuser la clôture demandée")
    @PreAuthorize("hasAuthority('CLORE_BUDGET_EXERCICE')")
    @PostMapping("/refuser")
    public ClotureOutput refuserCloture(@PathVariable Integer annee, @Valid @RequestBody RefuserClotureRequest request) {
        return refuserClotureUseCase.execute(new RefuserClotureInput(annee, request.motif()));
    }

    @Operation(summary = "Proposer le report de restes sur l'exercice suivant")
    @PreAuthorize("hasAuthority('PREPARER_BUDGET_CLOTURE')")
    @PostMapping("/reports")
    public List<ReportOutput> proposerReports(@PathVariable Integer annee,
                                              @Valid @RequestBody ProposerReportsRequest request) {
        return proposerReportsUseCase.execute(new ProposerReportsInput(annee, request.restes()));
    }

    @Operation(summary = "Désigner la ligne de l'exercice suivant qui reprend un report")
    @PreAuthorize("hasAuthority('PREPARER_BUDGET_CLOTURE')")
    @PostMapping("/reports/{reportId}/ligne")
    public ReportOutput designerLigne(@PathVariable Integer annee, @PathVariable UUID reportId,
                                      @Valid @RequestBody DesignerLigneRequest request) {
        return designerLigneReportUseCase.execute(new DesignerLigneInput(annee, reportId, request.ligneSourceId(),
                request.ligneCibleId()));
    }

    /** Un report accepté désengage le reste ici et l'engage sur l'exercice suivant ; tous passent, ou aucun. */
    @Operation(summary = "Décider des reports proposés")
    @PreAuthorize("hasAuthority('CLORE_BUDGET_EXERCICE')")
    @PostMapping("/reports/decider")
    public List<ReportOutput> deciderReports(@PathVariable Integer annee,
                                             @Valid @RequestBody DeciderReportsRequest request) {
        return deciderReportsUseCase.execute(new DeciderReportsInput(annee, request.reportIds(), request.accepter(),
                request.motif()));
    }
}
