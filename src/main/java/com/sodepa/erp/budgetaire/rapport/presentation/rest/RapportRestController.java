package com.sodepa.erp.budgetaire.rapport.presentation.rest;

import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.rapport.application.inputs.ExporterRapportInput;
import com.sodepa.erp.budgetaire.rapport.application.inputs.GenererRapportsInput;
import com.sodepa.erp.budgetaire.rapport.application.inputs.ListerRapportsInput;
import com.sodepa.erp.budgetaire.rapport.application.outputs.GenerationRapportsOutput;
import com.sodepa.erp.budgetaire.rapport.application.outputs.RapportDetailOutput;
import com.sodepa.erp.budgetaire.rapport.application.outputs.RapportOutput;
import com.sodepa.erp.budgetaire.rapport.application.usecase.ConsulterRapportUseCase;
import com.sodepa.erp.budgetaire.rapport.application.usecase.ExporterRapportUseCase;
import com.sodepa.erp.budgetaire.rapport.application.usecase.GenererRapportsUseCase;
import com.sodepa.erp.budgetaire.rapport.application.usecase.ListerRapportsUseCase;
import com.sodepa.erp.budgetaire.rapport.application.usecase.RemettreRapportUseCase;
import com.sodepa.erp.budgetaire.rapport.infrastructure.entities.TypeRapport;
import com.sodepa.erp.budgetaire.rapport.presentation.requests.GenererRapportsRequest;
import com.sodepa.erp.utils.PageRecord;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Rapports mensuels et trimestriels (US-BUD-404 à US-BUD-406). */
@RestController
@RequestMapping("/api/budget/rapports")
@RequiredArgsConstructor
@Tag(name = "Budget — rapports", description = "Rapports mensuels des unités et de la SODEPA, rapport trimestriel")
public class RapportRestController {

    private final ListerRapportsUseCase listerRapportsUseCase;
    private final ConsulterRapportUseCase consulterRapportUseCase;
    private final ExporterRapportUseCase exporterRapportUseCase;
    private final GenererRapportsUseCase genererRapportsUseCase;
    private final RemettreRapportUseCase remettreRapportUseCase;

    @Operation(summary = "Lister les rapports du périmètre")
    @PreAuthorize("hasAuthority('GET_BUDGET_RAPPORT_INFO')")
    @GetMapping
    public PageRecord<RapportOutput> listerRapports(@RequestParam(required = false) TypeRapport type,
                                                    @RequestParam(required = false) Integer annee,
                                                    @RequestParam(required = false) Integer periode,
                                                    @RequestParam(required = false) UUID structureId,
                                                    @PageableDefault(size = 20) Pageable pageable) {
        return listerRapportsUseCase.execute(new ListerRapportsInput(type, annee, periode, structureId, pageable));
    }

    /** Recalculé à chaque lecture jusqu'à la remise, figé ensuite. */
    @Operation(summary = "Consulter un rapport")
    @PreAuthorize("hasAuthority('GET_BUDGET_RAPPORT_INFO')")
    @GetMapping("/{rapportId}")
    public RapportDetailOutput consulterRapport(@PathVariable UUID rapportId) {
        return consulterRapportUseCase.execute(rapportId);
    }

    @Operation(summary = "Exporter un rapport en Excel ou en PDF")
    @PreAuthorize("hasAuthority('GET_BUDGET_RAPPORT_INFO')")
    @GetMapping("/{rapportId}/export")
    public ResponseEntity<byte[]> exporterRapport(@PathVariable UUID rapportId, @RequestParam FormatExport format) {
        return exporterRapportUseCase.execute(new ExporterRapportInput(rapportId, format)).enReponse();
    }

    /** Refusé en 409 tant que la période n'est pas terminée. */
    @Operation(summary = "Générer les rapports manquants d'une période")
    @PreAuthorize("hasAuthority('ETABLIR_BUDGET_RAPPORT')")
    @PostMapping("/generer")
    public GenerationRapportsOutput genererRapports(@Valid @RequestBody GenererRapportsRequest request) {
        return genererRapportsUseCase.execute(new GenererRapportsInput(request.type(), request.annee(),
                request.periode()));
    }

    @Operation(summary = "Remettre un rapport : son contenu ne change plus")
    @PreAuthorize("hasAuthority('ETABLIR_BUDGET_RAPPORT')")
    @PostMapping("/{rapportId}/remettre")
    public RapportDetailOutput remettreRapport(@PathVariable UUID rapportId) {
        return remettreRapportUseCase.execute(rapportId);
    }
}
