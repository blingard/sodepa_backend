package com.sodepa.erp.budgetaire.programmation.presentation.rest;

import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.programmation.application.inputs.DossierProgrammeInput;
import com.sodepa.erp.budgetaire.programmation.application.inputs.ExporterCampagneInput;
import com.sodepa.erp.budgetaire.programmation.application.inputs.RedigerPerformanceInput;
import com.sodepa.erp.budgetaire.programmation.application.inputs.RenvoyerDossierInput;
import com.sodepa.erp.budgetaire.programmation.application.inputs.ReviserCdmtInput;
import com.sodepa.erp.budgetaire.programmation.application.outputs.CdmtOutput;
import com.sodepa.erp.budgetaire.programmation.application.outputs.PerformanceOutput;
import com.sodepa.erp.budgetaire.programmation.application.outputs.ProgrammationOutput;
import com.sodepa.erp.budgetaire.programmation.application.usecase.ConsulterCdmtUseCase;
import com.sodepa.erp.budgetaire.programmation.application.usecase.ConsulterPerformanceUseCase;
import com.sodepa.erp.budgetaire.programmation.application.usecase.ConsulterProgrammationUseCase;
import com.sodepa.erp.budgetaire.programmation.application.usecase.ExporterCdmtConsolideUseCase;
import com.sodepa.erp.budgetaire.programmation.application.usecase.ExporterPpaUseCase;
import com.sodepa.erp.budgetaire.programmation.application.usecase.RedigerPerformanceUseCase;
import com.sodepa.erp.budgetaire.programmation.application.usecase.RenvoyerCdmtUseCase;
import com.sodepa.erp.budgetaire.programmation.application.usecase.RenvoyerPerformanceUseCase;
import com.sodepa.erp.budgetaire.programmation.application.usecase.ReviserCdmtUseCase;
import com.sodepa.erp.budgetaire.programmation.application.usecase.SoumettreCdmtUseCase;
import com.sodepa.erp.budgetaire.programmation.application.usecase.SoumettrePerformanceUseCase;
import com.sodepa.erp.budgetaire.programmation.application.usecase.ValiderCdmtUseCase;
import com.sodepa.erp.budgetaire.programmation.application.usecase.ValiderPerformanceUseCase;
import com.sodepa.erp.budgetaire.programmation.presentation.requests.RedigerPerformanceRequest;
import com.sodepa.erp.budgetaire.programmation.presentation.requests.RenvoyerDossierRequest;
import com.sodepa.erp.budgetaire.programmation.presentation.requests.ReviserCdmtRequest;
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

import java.util.UUID;

/** CDMT et projets de performance des programmes (US-BUD-505, US-BUD-506, US-BUD-510). */
@RestController
@RequestMapping("/api/budget/campagnes/{annee}/programmation")
@RequiredArgsConstructor
@Tag(name = "Budget — programmation", description = "CDMT et projets de performance des programmes, et leur consolidation")
public class ProgrammationRestController {

    private final ConsulterProgrammationUseCase consulterProgrammationUseCase;
    private final ConsulterCdmtUseCase consulterCdmtUseCase;
    private final ReviserCdmtUseCase reviserCdmtUseCase;
    private final SoumettreCdmtUseCase soumettreCdmtUseCase;
    private final ValiderCdmtUseCase validerCdmtUseCase;
    private final RenvoyerCdmtUseCase renvoyerCdmtUseCase;
    private final ExporterCdmtConsolideUseCase exporterCdmtConsolideUseCase;
    private final ConsulterPerformanceUseCase consulterPerformanceUseCase;
    private final RedigerPerformanceUseCase redigerPerformanceUseCase;
    private final SoumettrePerformanceUseCase soumettrePerformanceUseCase;
    private final ValiderPerformanceUseCase validerPerformanceUseCase;
    private final RenvoyerPerformanceUseCase renvoyerPerformanceUseCase;
    private final ExporterPpaUseCase exporterPpaUseCase;

    @Operation(summary = "Consulter l'avancement des programmes et le CDMT consolidé")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @GetMapping
    public ProgrammationOutput consulterProgrammation(@PathVariable Integer annee) {
        return consulterProgrammationUseCase.execute(annee);
    }

    @Operation(summary = "Exporter le CDMT consolidé en Excel ou en PDF")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @GetMapping("/cdmt/export")
    public ResponseEntity<byte[]> exporterCdmtConsolide(@PathVariable Integer annee,
                                                        @RequestParam FormatExport format) {
        return exporterCdmtConsolideUseCase.execute(new ExporterCampagneInput(annee, format)).enReponse();
    }

    @Operation(summary = "Exporter le projet de performance annuel en Excel ou en PDF")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @GetMapping("/performances/export")
    public ResponseEntity<byte[]> exporterPpa(@PathVariable Integer annee, @RequestParam FormatExport format) {
        return exporterPpaUseCase.execute(new ExporterCampagneInput(annee, format)).enReponse();
    }

    @Operation(summary = "Consulter le CDMT d'un programme")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @GetMapping("/cdmt/{programmeId}")
    public CdmtOutput consulterCdmt(@PathVariable Integer annee, @PathVariable UUID programmeId) {
        return consulterCdmtUseCase.execute(new DossierProgrammeInput(annee, programmeId));
    }

    /** Ouvert au seul chef du programme. */
    @Operation(summary = "Enregistrer le CDMT d'un programme")
    @PreAuthorize("hasAuthority('PROGRAMMER_BUDGET')")
    @PutMapping("/cdmt/{programmeId}")
    public CdmtOutput reviserCdmt(@PathVariable Integer annee, @PathVariable UUID programmeId,
                                          @Valid @RequestBody ReviserCdmtRequest request) {
        return reviserCdmtUseCase.execute(new ReviserCdmtInput(annee, programmeId, request.activites()));
    }

    @Operation(summary = "Soumettre le CDMT au groupe de travail")
    @PreAuthorize("hasAuthority('PROGRAMMER_BUDGET')")
    @PostMapping("/cdmt/{programmeId}/soumettre")
    public CdmtOutput soumettreCdmt(@PathVariable Integer annee, @PathVariable UUID programmeId) {
        return soumettreCdmtUseCase.execute(new DossierProgrammeInput(annee, programmeId));
    }

    /** Réservé au président et au secrétaire du groupe de travail ; l'adaptateur contrôle ce rôle. */
    @Operation(summary = "Valider le CDMT au nom du groupe de travail")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @PostMapping("/cdmt/{programmeId}/valider")
    public CdmtOutput validerCdmt(@PathVariable Integer annee, @PathVariable UUID programmeId) {
        return validerCdmtUseCase.execute(new DossierProgrammeInput(annee, programmeId));
    }

    /** Réservé au président et au secrétaire du groupe de travail ; l'adaptateur contrôle ce rôle. */
    @Operation(summary = "Renvoyer le CDMT au chef de programme, avec un motif")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @PostMapping("/cdmt/{programmeId}/renvoyer")
    public CdmtOutput renvoyerCdmt(@PathVariable Integer annee, @PathVariable UUID programmeId,
                                          @Valid @RequestBody RenvoyerDossierRequest request) {
        return renvoyerCdmtUseCase.execute(new RenvoyerDossierInput(annee, programmeId, request.motif()));
    }

    @Operation(summary = "Consulter le projet de performance d'un programme")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @GetMapping("/performances/{programmeId}")
    public PerformanceOutput consulterPerformance(@PathVariable Integer annee, @PathVariable UUID programmeId) {
        return consulterPerformanceUseCase.execute(new DossierProgrammeInput(annee, programmeId));
    }

    /** Ouvert au seul chef du programme. */
    @Operation(summary = "Enregistrer le projet de performance d'un programme")
    @PreAuthorize("hasAuthority('PROGRAMMER_BUDGET')")
    @PutMapping("/performances/{programmeId}")
    public PerformanceOutput redigerPerformance(@PathVariable Integer annee, @PathVariable UUID programmeId,
                                          @Valid @RequestBody RedigerPerformanceRequest request) {
        return redigerPerformanceUseCase.execute(new RedigerPerformanceInput(annee, programmeId, request.strategie(),
                request.objectifs(), request.moyens(), request.activites()));
    }

    @Operation(summary = "Soumettre le projet de performance au groupe de travail")
    @PreAuthorize("hasAuthority('PROGRAMMER_BUDGET')")
    @PostMapping("/performances/{programmeId}/soumettre")
    public PerformanceOutput soumettrePerformance(@PathVariable Integer annee, @PathVariable UUID programmeId) {
        return soumettrePerformanceUseCase.execute(new DossierProgrammeInput(annee, programmeId));
    }

    /** Réservé au président et au secrétaire du groupe de travail ; l'adaptateur contrôle ce rôle. */
    @Operation(summary = "Valider le projet de performance au nom du groupe de travail")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @PostMapping("/performances/{programmeId}/valider")
    public PerformanceOutput validerPerformance(@PathVariable Integer annee, @PathVariable UUID programmeId) {
        return validerPerformanceUseCase.execute(new DossierProgrammeInput(annee, programmeId));
    }

    /** Réservé au président et au secrétaire du groupe de travail ; l'adaptateur contrôle ce rôle. */
    @Operation(summary = "Renvoyer le projet de performance au chef de programme, avec un motif")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @PostMapping("/performances/{programmeId}/renvoyer")
    public PerformanceOutput renvoyerPerformance(@PathVariable Integer annee, @PathVariable UUID programmeId,
                                          @Valid @RequestBody RenvoyerDossierRequest request) {
        return renvoyerPerformanceUseCase.execute(new RenvoyerDossierInput(annee, programmeId, request.motif()));
    }
}
