package com.sodepa.erp.budgetaire.reallocation.presentation.rest;

import com.sodepa.erp.budgetaire.reallocation.application.Tutelle;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.ActeReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.AnalyserReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.DeciderReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.DonnerAvisInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.PrendreMesureInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.ReponseTutelleInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.TexteReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationDetailOutput;
import com.sodepa.erp.budgetaire.reallocation.application.usecase.AnalyserReallocationUseCase;
import com.sodepa.erp.budgetaire.reallocation.application.usecase.ClasserSansSuiteReallocationUseCase;
import com.sodepa.erp.budgetaire.reallocation.application.usecase.DeciderReallocationUseCase;
import com.sodepa.erp.budgetaire.reallocation.application.usecase.DemanderComplementReallocationUseCase;
import com.sodepa.erp.budgetaire.reallocation.application.usecase.DonnerAvisReallocationUseCase;
import com.sodepa.erp.budgetaire.reallocation.application.usecase.EnregistrerReponseTutelleUseCase;
import com.sodepa.erp.budgetaire.reallocation.application.usecase.EnregistrerResolutionReallocationUseCase;
import com.sodepa.erp.budgetaire.reallocation.application.usecase.ExecuterReallocationUseCase;
import com.sodepa.erp.budgetaire.reallocation.application.usecase.PrendreMesureConservatoireUseCase;
import com.sodepa.erp.budgetaire.reallocation.application.usecase.ProposerReallocationUseCase;
import com.sodepa.erp.budgetaire.reallocation.application.usecase.RenvoyerReallocationUseCase;
import com.sodepa.erp.budgetaire.reallocation.application.usecase.SaisirTutelleUseCase;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.ReponseAnalyse;
import com.sodepa.erp.budgetaire.reallocation.presentation.requests.AnalyserReallocationRequest;
import com.sodepa.erp.budgetaire.reallocation.presentation.requests.DeciderReallocationRequest;
import com.sodepa.erp.budgetaire.reallocation.presentation.requests.DonnerAvisRequest;
import com.sodepa.erp.budgetaire.reallocation.presentation.requests.PrendreMesureRequest;
import com.sodepa.erp.budgetaire.reallocation.presentation.requests.TexteReallocationRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.UUID;

/** Circuit d'une réallocation, de l'analyse à l'exécution (US-BUD-302 à 307, 309). */
@RestController
@RequestMapping("/api/budget/reallocations")
@RequiredArgsConstructor
@Tag(name = "Budget — circuit des réallocations", description = "Analyse, avis, décision, tutelles et exécution des réallocations")
public class CircuitReallocationRestController {

    private final AnalyserReallocationUseCase analyserReallocationUseCase;
    private final DemanderComplementReallocationUseCase demanderComplementReallocationUseCase;
    private final ClasserSansSuiteReallocationUseCase classerSansSuiteReallocationUseCase;
    private final ProposerReallocationUseCase proposerReallocationUseCase;
    private final RenvoyerReallocationUseCase renvoyerReallocationUseCase;
    private final DonnerAvisReallocationUseCase donnerAvisReallocationUseCase;
    private final DeciderReallocationUseCase deciderReallocationUseCase;
    private final PrendreMesureConservatoireUseCase prendreMesureConservatoireUseCase;
    private final EnregistrerResolutionReallocationUseCase enregistrerResolutionReallocationUseCase;
    private final SaisirTutelleUseCase saisirTutelleUseCase;
    private final EnregistrerReponseTutelleUseCase enregistrerReponseTutelleUseCase;
    private final ExecuterReallocationUseCase executerReallocationUseCase;

    /**
     * Formulaire multipart : la partie {@code analyse} (JSON) et la {@code note} signée. 409
     * {@code DEMANDE_NON_RECEVABLE} avec le montant {@code transferable}.
     */
    @Operation(summary = "Enregistrer la note technique et financière")
    @PreAuthorize("hasAuthority('ANALYSER_BUDGET_REALLOCATION')")
    @PostMapping(value = "/{id}/analyser", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ReallocationDetailOutput analyser(@PathVariable UUID id,
                                             @Valid @RequestPart("analyse") AnalyserReallocationRequest request,
                                             @RequestPart(value = "note", required = false) MultipartFile note) {
        return analyserReallocationUseCase.execute(new AnalyserReallocationInput(id, request.synthese(),
                request.points().stream().map(p -> new ReponseAnalyse(p.point(), p.satisfait(), p.observation())).toList(),
                note));
    }

    @Operation(summary = "Demander un complément au demandeur")
    @PreAuthorize("hasAuthority('ANALYSER_BUDGET_REALLOCATION')")
    @PostMapping("/{id}/demander_complement")
    public ReallocationDetailOutput demanderComplement(@PathVariable UUID id, @Valid @RequestBody TexteReallocationRequest request) {
        return demanderComplementReallocationUseCase.execute(new TexteReallocationInput(id, request.texte()));
    }

    @Operation(summary = "Classer une demande sans suite")
    @PreAuthorize("hasAuthority('ANALYSER_BUDGET_REALLOCATION')")
    @PostMapping("/{id}/classer_sans_suite")
    public ReallocationDetailOutput classerSansSuite(@PathVariable UUID id, @Valid @RequestBody TexteReallocationRequest request) {
        return classerSansSuiteReallocationUseCase.execute(new TexteReallocationInput(id, request.texte()));
    }

    /** Va au DG au niveau 1, au comité au-delà. */
    @Operation(summary = "Proposer une réallocation avec l'avis de la DAF")
    @PreAuthorize("hasAuthority('PROPOSER_BUDGET_REALLOCATION')")
    @PostMapping("/{id}/proposer")
    public ReallocationDetailOutput proposer(@PathVariable UUID id, @Valid @RequestBody TexteReallocationRequest request) {
        return proposerReallocationUseCase.execute(new TexteReallocationInput(id, request.texte()));
    }

    @Operation(summary = "Renvoyer une demande à l'analyse")
    @PreAuthorize("hasAuthority('PROPOSER_BUDGET_REALLOCATION')")
    @PostMapping("/{id}/renvoyer")
    public ReallocationDetailOutput renvoyer(@PathVariable UUID id, @Valid @RequestBody TexteReallocationRequest request) {
        return renvoyerReallocationUseCase.execute(new TexteReallocationInput(id, request.texte()));
    }

    /** Formulaire multipart : la partie {@code avis} (JSON) et le {@code procesVerbal}, facultatif. */
    @Operation(summary = "Enregistrer l'avis du comité")
    @PreAuthorize("hasAuthority('DONNER_AVIS_BUDGET_REALLOCATION')")
    @PostMapping(value = "/{id}/avis", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ReallocationDetailOutput donnerAvis(@PathVariable UUID id, @Valid @RequestPart("avis") DonnerAvisRequest request,
                                               @RequestPart(value = "procesVerbal", required = false) MultipartFile procesVerbal) {
        return donnerAvisReallocationUseCase.execute(new DonnerAvisInput(id, request.seanceLe(), request.membres(),
                request.sens(), request.opportunite(), request.regularite(), request.soutenabilite(), request.priorite(),
                request.financement(), procesVerbal));
    }

    @Operation(summary = "Enregistrer la décision du Directeur Général")
    @PreAuthorize("hasAuthority('DECIDER_BUDGET_REALLOCATION')")
    @PostMapping("/{id}/decision")
    public ReallocationDetailOutput decider(@PathVariable UUID id, @Valid @RequestBody DeciderReallocationRequest request) {
        return deciderReallocationUseCase.execute(new DeciderReallocationInput(id, request.decision(), request.commentaire()));
    }

    @Operation(summary = "Prendre une mesure conservatoire d'urgence")
    @PreAuthorize("hasAuthority('PRENDRE_MESURE_CONSERVATOIRE_BUDGET')")
    @PostMapping("/{id}/mesure_conservatoire")
    public ReallocationDetailOutput prendreMesure(@PathVariable UUID id, @Valid @RequestBody PrendreMesureRequest request) {
        return prendreMesureConservatoireUseCase.execute(new PrendreMesureInput(id, request.justification(),
                request.regularisationCa()));
    }

    @Operation(summary = "Enregistrer la résolution du Conseil d'Administration")
    @PreAuthorize("hasAuthority('ENREGISTRER_ACTE_BUDGET_REALLOCATION')")
    @PostMapping(value = "/{id}/resolution", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ReallocationDetailOutput enregistrerResolution(@PathVariable UUID id, @RequestParam String reference,
                                                          @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                                          @RequestPart(value = "document", required = false) MultipartFile document) {
        return enregistrerResolutionReallocationUseCase.execute(new ActeReallocationInput(id, null, reference, date, document));
    }

    @Operation(summary = "Enregistrer la saisine d'une tutelle")
    @PreAuthorize("hasAuthority('ENREGISTRER_ACTE_BUDGET_REALLOCATION')")
    @PostMapping(value = "/{id}/tutelles", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ReallocationDetailOutput saisirTutelle(@PathVariable UUID id, @RequestParam Tutelle tutelle,
                                                  @RequestParam String reference,
                                                  @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                                  @RequestPart(value = "document", required = false) MultipartFile document) {
        return saisirTutelleUseCase.execute(new ActeReallocationInput(id, tutelle, reference, date, document));
    }

    @Operation(summary = "Enregistrer la réponse d'une tutelle")
    @PreAuthorize("hasAuthority('ENREGISTRER_ACTE_BUDGET_REALLOCATION')")
    @PostMapping(value = "/{id}/tutelles/{saisineId}/reponse", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ReallocationDetailOutput enregistrerReponse(@PathVariable UUID id, @PathVariable UUID saisineId,
                                                       @RequestParam String reference,
                                                       @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                                       @RequestPart(value = "document", required = false) MultipartFile document) {
        return enregistrerReponseTutelleUseCase.execute(new ReponseTutelleInput(id, saisineId, reference, date, document));
    }

    /** 409 {@code CREDIT_INSUFFISANT} si la ligne source a été engagée depuis la décision ; la demande revient au budget. */
    @Operation(summary = "Exécuter une réallocation décidée")
    @PreAuthorize("hasAuthority('EXECUTER_BUDGET_REALLOCATION')")
    @PostMapping("/{id}/executer")
    public ReallocationDetailOutput executer(@PathVariable UUID id) {
        return executerReallocationUseCase.execute(id);
    }
}
