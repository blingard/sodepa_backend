package com.sodepa.erp.budgetaire.parametre.presentation.rest;

import com.sodepa.erp.budgetaire.commun.ChangerEtatRequest;
import com.sodepa.erp.budgetaire.commun.DeciderDemandeInput;
import com.sodepa.erp.budgetaire.commun.DeciderDemandeRequest;
import com.sodepa.erp.budgetaire.commun.DemandeBudgetaireOutput;
import com.sodepa.erp.budgetaire.parametre.application.inputs.AnnulerValeurInput;
import com.sodepa.erp.budgetaire.parametre.application.inputs.ProcedureAchatInput;
import com.sodepa.erp.budgetaire.parametre.application.inputs.ProgrammerValeurInput;
import com.sodepa.erp.budgetaire.parametre.application.outputs.FicheParametreOutput;
import com.sodepa.erp.budgetaire.parametre.application.outputs.ParametreOutput;
import com.sodepa.erp.budgetaire.parametre.application.outputs.ProcedureAchatOutput;
import com.sodepa.erp.budgetaire.parametre.application.outputs.TrancheAchatOutput;
import com.sodepa.erp.budgetaire.parametre.application.outputs.ValeurParametreOutput;
import com.sodepa.erp.budgetaire.parametre.application.usecase.AnnulerValeurUseCase;
import com.sodepa.erp.budgetaire.parametre.application.usecase.ConsulterParametreUseCase;
import com.sodepa.erp.budgetaire.parametre.application.usecase.DeciderDemandeParametreUseCase;
import com.sodepa.erp.budgetaire.parametre.application.usecase.DeterminerProcedureAchatUseCase;
import com.sodepa.erp.budgetaire.parametre.application.usecase.ListerDemandesParametreEnAttenteUseCase;
import com.sodepa.erp.budgetaire.parametre.application.usecase.ListerParametresUseCase;
import com.sodepa.erp.budgetaire.parametre.application.usecase.ListerTranchesAchatUseCase;
import com.sodepa.erp.budgetaire.parametre.application.usecase.ProgrammerValeurUseCase;
import com.sodepa.erp.budgetaire.parametre.presentation.requests.ProgrammerValeurRequest;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.utils.PageRecord;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Seuils et paramètres datés (US-BUD-112).
 *
 * <p>
 * Le catalogue des paramètres est fixe ; seules leurs valeurs se programment,
 * à une date d'effet future, et s'annulent tant qu'elles ne sont pas en
 * vigueur. Les dates s'échangent au format ISO ({@code 2027-03-01}).
 * </p>
 */
@RestController
@RequestMapping("/api/budget/parametres")
@RequiredArgsConstructor
@Tag(name = "Budget — seuils et paramètres", description = "Table unique des seuils et paramètres datés")
public class ParametreBudgetaireRestController {

    private final ProgrammerValeurUseCase programmerValeurUseCase;
    private final AnnulerValeurUseCase annulerValeurUseCase;
    private final DeciderDemandeParametreUseCase deciderDemandeParametreUseCase;
    private final ListerParametresUseCase listerParametresUseCase;
    private final ConsulterParametreUseCase consulterParametreUseCase;
    private final ListerTranchesAchatUseCase listerTranchesAchatUseCase;
    private final DeterminerProcedureAchatUseCase determinerProcedureAchatUseCase;
    private final ListerDemandesParametreEnAttenteUseCase listerDemandesParametreEnAttenteUseCase;

    @Operation(summary = "Soumettre une nouvelle valeur datée d'un paramètre")
    @PreAuthorize("hasAuthority('INIT_UPDATE_BUDGET_PARAMETRE')")
    @PostMapping("/{code}/init_programmer")
    public ResponseEntity<SubmissionOutput> initProgrammer(@PathVariable String code,
                                                           @Valid @RequestBody ProgrammerValeurRequest request) {
        return ResponseEntity.accepted().body(programmerValeurUseCase.execute(new ProgrammerValeurInput(
                code, request.valeur(), request.dateEffet(), request.acteReference())));
    }

    @Operation(summary = "Soumettre l'annulation d'une valeur programmée, pas encore en vigueur")
    @PreAuthorize("hasAuthority('INIT_UPDATE_BUDGET_PARAMETRE')")
    @PostMapping("/{code}/valeurs/{valeurId}/init_annuler")
    public ResponseEntity<SubmissionOutput> initAnnuler(@PathVariable String code, @PathVariable UUID valeurId,
                                                        @Valid @RequestBody ChangerEtatRequest request) {
        return ResponseEntity.accepted().body(annulerValeurUseCase.execute(
                new AnnulerValeurInput(code, valeurId, request.motif())));
    }

    @Operation(summary = "Valider ou rejeter une demande portant sur un paramètre")
    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_BUDGET_PARAMETRE')")
    @PostMapping("/validate_or_reject/{requestId}")
    @ResponseStatus(HttpStatus.OK)
    public void decider(@PathVariable UUID requestId, @Valid @RequestBody DeciderDemandeRequest request) {
        deciderDemandeParametreUseCase.execute(new DeciderDemandeInput(requestId, request.decision(), request.notes()));
    }

    @Operation(summary = "Demandes sur les paramètres en attente de décision")
    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_BUDGET_PARAMETRE')")
    @GetMapping("/pending")
    @ResponseStatus(HttpStatus.OK)
    public PageRecord<DemandeBudgetaireOutput<ValeurParametreOutput>> demandesEnAttente(
            @PageableDefault(size = 20) Pageable pageable) {
        return listerDemandesParametreEnAttenteUseCase.execute(pageable);
    }

    @Operation(summary = "Lister les paramètres avec leur valeur en vigueur à une date (aujourd'hui par défaut)")
    @PreAuthorize("hasAuthority('GET_BUDGET_PARAMETRE_INFO')")
    @GetMapping
    @ResponseStatus(HttpStatus.OK)
    public List<ParametreOutput> lister(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return listerParametresUseCase.execute(date);
    }

    @Operation(summary = "Tranches d'achat bornées par les seuils en vigueur à une date")
    @PreAuthorize("hasAuthority('GET_BUDGET_PARAMETRE_INFO')")
    @GetMapping("/tranches-achat")
    @ResponseStatus(HttpStatus.OK)
    public List<TrancheAchatOutput> tranchesAchat(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return listerTranchesAchatUseCase.execute(date);
    }

    @Operation(summary = "Procédure d'achat qu'impose un montant à une date")
    @PreAuthorize("hasAuthority('GET_BUDGET_PARAMETRE_INFO')")
    @GetMapping("/procedure-achat")
    @ResponseStatus(HttpStatus.OK)
    public ProcedureAchatOutput procedureAchat(
            @RequestParam BigDecimal montant,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return determinerProcedureAchatUseCase.execute(new ProcedureAchatInput(montant, date));
    }

    @Operation(summary = "Consulter un paramètre et l'historique de ses valeurs")
    @PreAuthorize("hasAuthority('GET_BUDGET_PARAMETRE_INFO')")
    @GetMapping("/{code}")
    @ResponseStatus(HttpStatus.OK)
    public FicheParametreOutput consulter(@PathVariable String code) {
        return consulterParametreUseCase.execute(code);
    }
}
