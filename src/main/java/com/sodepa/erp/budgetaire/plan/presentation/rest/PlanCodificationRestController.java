package com.sodepa.erp.budgetaire.plan.presentation.rest;

import com.sodepa.erp.budgetaire.commun.DeciderDemandeInput;
import com.sodepa.erp.budgetaire.commun.DeciderDemandeRequest;
import com.sodepa.erp.budgetaire.commun.DemandeBudgetaireOutput;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.plan.application.controle.EcartPlan;
import com.sodepa.erp.budgetaire.plan.application.controle.TypeEcart;
import com.sodepa.erp.budgetaire.plan.application.inputs.AnalyserPlanInput;
import com.sodepa.erp.budgetaire.plan.application.inputs.ComparerPlansInput;
import com.sodepa.erp.budgetaire.plan.application.inputs.DocumentPlanInput;
import com.sodepa.erp.budgetaire.plan.application.inputs.EcartsPlanInput;
import com.sodepa.erp.budgetaire.plan.application.inputs.ImporterPlanInput;
import com.sodepa.erp.budgetaire.plan.application.outputs.ComparaisonPlanOutput;
import com.sodepa.erp.budgetaire.plan.application.outputs.RapportPlanOutput;
import com.sodepa.erp.budgetaire.plan.application.outputs.VersionPlanDetailOutput;
import com.sodepa.erp.budgetaire.plan.application.outputs.VersionPlanOutput;
import com.sodepa.erp.budgetaire.plan.application.usecase.AnalyserPlanUseCase;
import com.sodepa.erp.budgetaire.plan.application.usecase.ComparerPlansUseCase;
import com.sodepa.erp.budgetaire.plan.application.usecase.ConsulterVersionPlanUseCase;
import com.sodepa.erp.budgetaire.plan.application.usecase.DeciderDemandePlanUseCase;
import com.sodepa.erp.budgetaire.plan.application.usecase.ImporterPlanUseCase;
import com.sodepa.erp.budgetaire.plan.application.usecase.ListerDemandesPlanEnAttenteUseCase;
import com.sodepa.erp.budgetaire.plan.application.usecase.ListerEcartsPlanUseCase;
import com.sodepa.erp.budgetaire.plan.application.usecase.ListerVersionsPlanUseCase;
import com.sodepa.erp.budgetaire.plan.application.usecase.TelechargerDocumentPlanUseCase;
import com.sodepa.erp.budgetaire.plan.application.usecase.TelechargerModelePlanUseCase;
import com.sodepa.erp.budgetaire.plan.presentation.requests.AnalyserPlanRequest;
import com.sodepa.erp.budgetaire.plan.presentation.requests.ImporterPlanRequest;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.utils.PageRecord;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Plan de codification : import et versions (F-BUD-002, US-BUD-106).
 *
 * <p>
 * Aucune logique ici : chaque route convertit sa requête et délègue. Droits,
 * contrôles du fichier et maker-checker sont dans {@code PlanCodificationAdapter}.
 * Le parcours : {@code GET /modele}, {@code POST /analyser} autant de fois que
 * voulu, puis {@code POST /init_import}, qui répond 202 ; la version ne
 * s'applique qu'après validation par un second utilisateur.
 * </p>
 */
@RestController
@RequestMapping("/api/budget/plans-codification")
@RequiredArgsConstructor
@Tag(name = "Budget — plan de codification", description = "Import et versions du plan de codification signé")
public class PlanCodificationRestController {

    private final TelechargerModelePlanUseCase telechargerModelePlanUseCase;
    private final AnalyserPlanUseCase analyserPlanUseCase;
    private final ImporterPlanUseCase importerPlanUseCase;
    private final DeciderDemandePlanUseCase deciderDemandePlanUseCase;
    private final ListerDemandesPlanEnAttenteUseCase listerDemandesPlanEnAttenteUseCase;
    private final ListerEcartsPlanUseCase listerEcartsPlanUseCase;
    private final TelechargerDocumentPlanUseCase telechargerDocumentPlanUseCase;
    private final ListerVersionsPlanUseCase listerVersionsPlanUseCase;
    private final ConsulterVersionPlanUseCase consulterVersionPlanUseCase;
    private final ComparerPlansUseCase comparerPlansUseCase;

    /** Versions du plan, de la plus lointaine date d'effet à la plus ancienne, avec leur statut du jour. */
    @Operation(summary = "Versions du plan de codification")
    @PreAuthorize("hasAuthority('GET_BUDGET_NOMENCLATURE_INFO')")
    @GetMapping
    @ResponseStatus(HttpStatus.OK)
    public PageRecord<VersionPlanOutput> lister(@PageableDefault(size = 20) Pageable pageable) {
        return listerVersionsPlanUseCase.execute(pageable);
    }

    /** Différences entre deux versions ; sans {@code a}, avec la nomenclature du jour. */
    @Operation(summary = "Comparer deux versions du plan de codification, ou une version à la nomenclature du jour")
    @PreAuthorize("hasAuthority('GET_BUDGET_NOMENCLATURE_INFO')")
    @GetMapping("/comparer")
    @ResponseStatus(HttpStatus.OK)
    public ComparaisonPlanOutput comparer(@RequestParam UUID de, @RequestParam(required = false) UUID a) {
        return comparerPlansUseCase.execute(new ComparerPlansInput(de, a));
    }

    /** Une version : son en-tête et l'arbre qu'elle a signé. */
    @Operation(summary = "Consulter une version du plan de codification")
    @PreAuthorize("hasAuthority('GET_BUDGET_NOMENCLATURE_INFO')")
    @GetMapping("/{id}")
    @ResponseStatus(HttpStatus.OK)
    public VersionPlanDetailOutput consulter(@PathVariable UUID id) {
        return consulterVersionPlanUseCase.execute(id);
    }

    /** Le modèle d'import, prérempli avec le plan en vigueur : on le corrige, puis on le réimporte. */
    @Operation(summary = "Télécharger le modèle d'import, prérempli avec le plan en vigueur")
    @PreAuthorize("hasAuthority('INIT_IMPORT_BUDGET_PLAN_CODIFICATION')")
    @GetMapping("/modele")
    public ResponseEntity<byte[]> modele() {
        return piece(telechargerModelePlanUseCase.execute(null));
    }

    /**
     * Analyse à blanc d'un classeur : erreurs ligne par ligne, avertissements
     * et écarts contre le plan en vigueur. Rien n'est enregistré ; répond 200
     * même pour un fichier en erreur.
     */
    @Operation(summary = "Analyser un fichier de plan de codification, sans rien enregistrer")
    @PreAuthorize("hasAuthority('INIT_IMPORT_BUDGET_PLAN_CODIFICATION')")
    @PostMapping(value = "/analyser", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.OK)
    public RapportPlanOutput analyser(@Valid @ModelAttribute AnalyserPlanRequest request) {
        return analyserPlanUseCase.execute(new AnalyserPlanInput(request.fichier(), request.dateEffet()));
    }

    /**
     * Soumet une version signée du plan. Un fichier en erreur rend 400
     * {@code PLAN_EN_ERREUR}, avec le rapport dans {@code details}.
     */
    @Operation(summary = "Soumettre l'import d'une version signée du plan de codification")
    @PreAuthorize("hasAuthority('INIT_IMPORT_BUDGET_PLAN_CODIFICATION')")
    @PostMapping(value = "/init_import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<SubmissionOutput> initImporter(@Valid @ModelAttribute ImporterPlanRequest request) {
        return ResponseEntity.accepted().body(importerPlanUseCase.execute(new ImporterPlanInput(request.fichier(),
                request.document(), request.reference(), request.dateSignature(), request.dateEffet())));
    }

    /**
     * Valide ou rejette l'import d'un plan.
     *
     * @param requestId identifiant de la <strong>demande</strong>, pas de la version
     */
    @Operation(summary = "Valider ou rejeter l'import d'un plan de codification")
    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_BUDGET_PLAN_CODIFICATION')")
    @PostMapping("/validate_or_reject/{requestId}")
    @ResponseStatus(HttpStatus.OK)
    public void decider(@PathVariable UUID requestId, @Valid @RequestBody DeciderDemandeRequest request) {
        deciderDemandePlanUseCase.execute(new DeciderDemandeInput(requestId, request.decision(), request.notes()));
    }

    /** Imports en attente que l'appelant peut trancher (les siens exclus). */
    @Operation(summary = "Imports de plan de codification en attente de décision")
    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_BUDGET_PLAN_CODIFICATION')")
    @GetMapping("/pending")
    @ResponseStatus(HttpStatus.OK)
    public PageRecord<DemandeBudgetaireOutput<VersionPlanOutput>> demandesEnAttente(
            @PageableDefault(size = 20) Pageable pageable) {
        return listerDemandesPlanEnAttenteUseCase.execute(pageable);
    }

    /** Écarts d'une version, tels que le validateur les a lus ; filtrables par type. */
    @Operation(summary = "Écarts d'une version du plan de codification")
    @PreAuthorize("hasAuthority('GET_BUDGET_NOMENCLATURE_INFO')")
    @GetMapping("/{id}/ecarts")
    @ResponseStatus(HttpStatus.OK)
    public PageRecord<EcartPlan> ecarts(@PathVariable UUID id, @RequestParam(required = false) TypeEcart type,
                                        @PageableDefault(size = 50) Pageable pageable) {
        return listerEcartsPlanUseCase.execute(new EcartsPlanInput(id, type, pageable));
    }

    /** Pièce d'une version : le plan signé ou le classeur importé. */
    @Operation(summary = "Télécharger une pièce d'une version du plan (plan signé, classeur importé)")
    @PreAuthorize("hasAuthority('GET_BUDGET_NOMENCLATURE_INFO')")
    @GetMapping("/{id}/documents/{documentId}")
    public ResponseEntity<byte[]> document(@PathVariable UUID id, @PathVariable UUID documentId) {
        return piece(telechargerDocumentPlanUseCase.execute(new DocumentPlanInput(id, documentId)));
    }

    private static ResponseEntity<byte[]> piece(FichierExport fichier) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(fichier.typeMime()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(fichier.nomFichier(), StandardCharsets.UTF_8).build().toString())
                .body(fichier.contenu());
    }
}
