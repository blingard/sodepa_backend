package com.sodepa.erp.budgetaire.anomalie.presentation.rest;

import com.sodepa.erp.budgetaire.anomalie.application.inputs.ListerAnomaliesInput;
import com.sodepa.erp.budgetaire.anomalie.application.inputs.TraiterAnomalieInput;
import com.sodepa.erp.budgetaire.anomalie.application.outputs.AnomalieOutput;
import com.sodepa.erp.budgetaire.anomalie.application.usecase.ListerAnomaliesUseCase;
import com.sodepa.erp.budgetaire.anomalie.application.usecase.TraiterAnomalieUseCase;
import com.sodepa.erp.budgetaire.anomalie.infrastructure.entities.EtatAnomalie;
import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.depense.presentation.requests.MotifRequest;
import com.sodepa.erp.budgetaire.etat.application.inputs.ExporterListeInput;
import com.sodepa.erp.budgetaire.etat.application.usecase.ExporterAnomaliesUseCase;
import com.sodepa.erp.utils.PageRecord;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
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

/** Échanges avec les autres modules que le budget n'a pas pu suivre (RG-BUD-039). */
@RestController
@RequestMapping("/api/budget/anomalies")
@RequiredArgsConstructor
@Tag(name = "Budget — anomalies", description = "Échanges avec les autres modules à régulariser")
public class AnomalieRestController {

    private final ListerAnomaliesUseCase listerAnomaliesUseCase;
    private final ExporterAnomaliesUseCase exporterAnomaliesUseCase;
    private final TraiterAnomalieUseCase traiterAnomalieUseCase;

    @Operation(summary = "Lister les anomalies")
    @PreAuthorize("hasAuthority('TRAITER_BUDGET_ANOMALIE')")
    @GetMapping
    public PageRecord<AnomalieOutput> lister(@RequestParam(defaultValue = "OUVERTE") EtatAnomalie etat,
                                             Pageable pageable) {
        return listerAnomaliesUseCase.execute(new ListerAnomaliesInput(etat, pageable));
    }

    /** Toutes les lignes de la liste filtrée, sans pagination. */
    @Operation(summary = "Exporter les anomalies (XLSX ou PDF)")
    @PreAuthorize("hasAuthority('TRAITER_BUDGET_ANOMALIE')")
    @GetMapping("/export")
    public ResponseEntity<byte[]> exporterAnomalies(@RequestParam(defaultValue = "OUVERTE") EtatAnomalie etat,
                                                    @RequestParam(required = false) FormatExport format) {
        return exporterAnomaliesUseCase.execute(new ExporterListeInput<>(
                new ListerAnomaliesInput(etat, Pageable.unpaged()), format)).enReponse();
    }

    @Operation(summary = "Clore une anomalie régularisée")
    @PreAuthorize("hasAuthority('TRAITER_BUDGET_ANOMALIE')")
    @PostMapping("/{id}/traiter")
    public AnomalieOutput traiter(@PathVariable UUID id, @Valid @RequestBody MotifRequest request) {
        return traiterAnomalieUseCase.execute(new TraiterAnomalieInput(id, request.motif()));
    }
}
