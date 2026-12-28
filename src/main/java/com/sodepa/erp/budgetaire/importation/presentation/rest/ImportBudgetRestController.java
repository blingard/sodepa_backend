package com.sodepa.erp.budgetaire.importation.presentation.rest;

import com.sodepa.erp.budgetaire.commun.DeciderDemandeInput;
import com.sodepa.erp.budgetaire.commun.DeciderDemandeRequest;
import com.sodepa.erp.budgetaire.commun.DemandeBudgetaireOutput;
import com.sodepa.erp.budgetaire.importation.application.inputs.ImporterBudgetInput;
import com.sodepa.erp.budgetaire.importation.application.inputs.LignesVersionBudgetInput;
import com.sodepa.erp.budgetaire.importation.application.inputs.ListerVersionsBudgetInput;
import com.sodepa.erp.budgetaire.importation.application.outputs.LigneVersionBudgetOutput;
import com.sodepa.erp.budgetaire.importation.application.outputs.RapportBudgetOutput;
import com.sodepa.erp.budgetaire.importation.application.outputs.VersionBudgetOutput;
import com.sodepa.erp.budgetaire.importation.application.usecase.AnalyserBudgetUseCase;
import com.sodepa.erp.budgetaire.importation.application.usecase.DeciderImportBudgetUseCase;
import com.sodepa.erp.budgetaire.importation.application.usecase.ImporterBudgetUseCase;
import com.sodepa.erp.budgetaire.importation.application.usecase.ListerImportsBudgetEnAttenteUseCase;
import com.sodepa.erp.budgetaire.importation.application.usecase.ListerLignesVersionBudgetUseCase;
import com.sodepa.erp.budgetaire.importation.application.usecase.ListerVersionsBudgetUseCase;
import com.sodepa.erp.budgetaire.importation.application.usecase.TelechargerFichierVersionBudgetUseCase;
import com.sodepa.erp.budgetaire.importation.application.usecase.TelechargerModeleBudgetUseCase;
import com.sodepa.erp.budgetaire.importation.presentation.requests.ImporterBudgetRequest;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.utils.PageRecord;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Import du budget préparé hors de l'ERP et versions importées (US-BUD-111). Aucune logique ici. */
@RestController
@RequestMapping("/api/budget/versions")
@RequiredArgsConstructor
@Tag(name = "Budget — import du budget", description = "Modèle, aperçu, soumission et versions importées")
public class ImportBudgetRestController {

    private final TelechargerModeleBudgetUseCase telechargerModeleBudgetUseCase;
    private final AnalyserBudgetUseCase analyserBudgetUseCase;
    private final ImporterBudgetUseCase importerBudgetUseCase;
    private final DeciderImportBudgetUseCase deciderImportBudgetUseCase;
    private final ListerImportsBudgetEnAttenteUseCase listerImportsBudgetEnAttenteUseCase;
    private final ListerVersionsBudgetUseCase listerVersionsBudgetUseCase;
    private final ListerLignesVersionBudgetUseCase listerLignesVersionBudgetUseCase;
    private final TelechargerFichierVersionBudgetUseCase telechargerFichierVersionBudgetUseCase;

    /** Le modèle Excel, avec les référentiels actifs en listes de choix. */
    @Operation(summary = "Télécharger le modèle d'import du budget")
    @PreAuthorize("hasAuthority('INIT_IMPORT_BUDGET_LIGNES')")
    @GetMapping("/modele")
    public ResponseEntity<byte[]> modele() {
        return telechargerModeleBudgetUseCase.execute(null).enReponse();
    }

    /** Aperçu : nombre de lignes et totaux par section, ou erreurs ligne par ligne. Répond 200 dans les deux cas. */
    @Operation(summary = "Analyser un fichier de budget, sans rien enregistrer")
    @PreAuthorize("hasAuthority('INIT_IMPORT_BUDGET_LIGNES')")
    @PostMapping(value = "/analyser", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public RapportBudgetOutput analyser(@Valid @ModelAttribute ImporterBudgetRequest request) {
        return analyserBudgetUseCase.execute(new ImporterBudgetInput(request.exerciceId(), request.fichier(), null));
    }

    /** Soumet le fichier ; en erreur, 400 {@code BUDGET_EN_ERREUR} avec le rapport dans {@code details}. */
    @Operation(summary = "Soumettre l'import d'un budget")
    @PreAuthorize("hasAuthority('INIT_IMPORT_BUDGET_LIGNES')")
    @PostMapping(value = "/init_import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<SubmissionOutput> initImporter(@Valid @ModelAttribute ImporterBudgetRequest request) {
        return ResponseEntity.accepted().body(importerBudgetUseCase.execute(
                new ImporterBudgetInput(request.exerciceId(), request.fichier(), request.commentaire())));
    }

    /** @param requestId identifiant de la <strong>demande</strong>, pas de la version */
    @Operation(summary = "Valider ou rejeter l'import d'un budget")
    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_BUDGET_IMPORT')")
    @PostMapping("/validate_or_reject/{requestId}")
    public void decider(@PathVariable UUID requestId, @Valid @RequestBody DeciderDemandeRequest request) {
        deciderImportBudgetUseCase.execute(new DeciderDemandeInput(requestId, request.decision(), request.notes()));
    }

    @Operation(summary = "Imports du budget en attente de décision")
    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_BUDGET_IMPORT')")
    @GetMapping("/pending")
    public PageRecord<DemandeBudgetaireOutput<VersionBudgetOutput>> demandesEnAttente(
            @PageableDefault(size = 20) Pageable pageable) {
        return listerImportsBudgetEnAttenteUseCase.execute(pageable);
    }

    @Operation(summary = "Versions importées du budget d'un exercice")
    @PreAuthorize("hasAuthority('GET_BUDGET_LIGNE_INFO')")
    @GetMapping
    public PageRecord<VersionBudgetOutput> lister(@RequestParam(required = false) UUID exerciceId,
                                                  @PageableDefault(size = 20) Pageable pageable) {
        return listerVersionsBudgetUseCase.execute(new ListerVersionsBudgetInput(exerciceId, pageable));
    }

    @Operation(summary = "Lignes d'une version importée du budget")
    @PreAuthorize("hasAuthority('GET_BUDGET_LIGNE_INFO')")
    @GetMapping("/{id}/lignes")
    public PageRecord<LigneVersionBudgetOutput> lignesDeVersion(@PathVariable UUID id,
                                                                @PageableDefault(size = 20) Pageable pageable) {
        return listerLignesVersionBudgetUseCase.execute(new LignesVersionBudgetInput(id, pageable));
    }

    @Operation(summary = "Télécharger le classeur d'une version importée")
    @PreAuthorize("hasAuthority('GET_BUDGET_LIGNE_INFO')")
    @GetMapping("/{id}/fichier")
    public ResponseEntity<byte[]> fichier(@PathVariable UUID id) {
        return telechargerFichierVersionBudgetUseCase.execute(id).enReponse();
    }
}
