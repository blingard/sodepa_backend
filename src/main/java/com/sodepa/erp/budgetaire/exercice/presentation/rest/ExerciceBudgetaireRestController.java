package com.sodepa.erp.budgetaire.exercice.presentation.rest;

import com.sodepa.erp.budgetaire.commun.DeciderDemandeRequest;
import com.sodepa.erp.budgetaire.commun.DemandeBudgetaireOutput;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.exercice.application.inputs.ApprouverExerciceInput;
import com.sodepa.erp.budgetaire.exercice.application.inputs.CreerExerciceInput;
import com.sodepa.erp.budgetaire.exercice.application.inputs.DeciderDemandeExerciceInput;
import com.sodepa.erp.budgetaire.exercice.application.inputs.DocumentExerciceInput;
import com.sodepa.erp.budgetaire.exercice.application.inputs.RendreExecutoireInput;
import com.sodepa.erp.budgetaire.exercice.application.outputs.BudgetExecutoireOutput;
import com.sodepa.erp.budgetaire.exercice.application.outputs.ExerciceBudgetaireOutput;
import com.sodepa.erp.budgetaire.exercice.application.usecase.ApprouverExerciceUseCase;
import com.sodepa.erp.budgetaire.exercice.application.usecase.ConsulterExerciceUseCase;
import com.sodepa.erp.budgetaire.exercice.application.usecase.CreerExerciceUseCase;
import com.sodepa.erp.budgetaire.exercice.application.usecase.DeciderDemandeExerciceUseCase;
import com.sodepa.erp.budgetaire.exercice.application.usecase.ListerDemandesExerciceEnAttenteUseCase;
import com.sodepa.erp.budgetaire.exercice.application.usecase.ListerExercicesUseCase;
import com.sodepa.erp.budgetaire.exercice.application.usecase.RendreExecutoireUseCase;
import com.sodepa.erp.budgetaire.exercice.application.usecase.TelechargerDocumentExerciceUseCase;
import com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.ExerciceBudgetaireAdapter;
import com.sodepa.erp.budgetaire.exercice.presentation.requests.ApprouverExerciceRequest;
import com.sodepa.erp.budgetaire.exercice.presentation.requests.CreerExerciceRequest;
import com.sodepa.erp.budgetaire.exercice.presentation.requests.RendreExecutoireRequest;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.share.doublons.VerificationCreation;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Exercices budgétaires (F-BUD-001).
 *
 * <p>
 * Aucune logique ici : chaque route convertit sa requête et délègue. Droits,
 * doublons et séparation maker-checker sont contrôlés par
 * {@code ExerciceBudgetaireAdapter}.
 * </p>
 */
@RestController
@RequestMapping("/api/budget/exercices")
@RequiredArgsConstructor
@Tag(name = "Budget — exercices", description = "Création, approbation et consultation des exercices budgétaires")
public class ExerciceBudgetaireRestController {

    private final CreerExerciceUseCase creerExerciceUseCase;
    private final DeciderDemandeExerciceUseCase deciderDemandeExerciceUseCase;
    private final ListerExercicesUseCase listerExercicesUseCase;
    private final ConsulterExerciceUseCase consulterExerciceUseCase;
    private final ListerDemandesExerciceEnAttenteUseCase listerDemandesExerciceEnAttenteUseCase;
    private final ApprouverExerciceUseCase approuverExerciceUseCase;
    private final TelechargerDocumentExerciceUseCase telechargerDocumentExerciceUseCase;
    private final RendreExecutoireUseCase rendreExecutoireUseCase;
    private final ExerciceBudgetaireAdapter exerciceAdapter;

    /**
     * Demande la création d'un exercice.
     *
     * <p>Répond 202 : l'exercice n'existe qu'après validation par un second
     * utilisateur. Le corps porte l'identifiant de la demande, à passer à
     * {@code validate_or_reject}, et celui de l'exercice à venir.</p>
     */
    @Operation(summary = "Soumettre la création d'un exercice budgétaire")
    @PreAuthorize("hasAuthority('INIT_CREATE_BUDGET_EXERCICE')")
    @PostMapping("/init_create")
    public ResponseEntity<SubmissionOutput> initCreer(@Valid @RequestBody CreerExerciceRequest request) {
        return ResponseEntity.accepted().body(creerExerciceUseCase.execute(new CreerExerciceInput(request.annee())));
    }

    /**
     * Contrôle une création sans rien écrire : année refusée, ou déjà prise
     * par un exercice, une demande ou une saisie de circuit en attente.
     */
    @Operation(summary = "Vérifier une création d'exercice budgétaire, sans rien écrire")
    @PreAuthorize("hasAuthority('INIT_CREATE_BUDGET_EXERCICE')")
    @PostMapping("/verifier-creation")
    public VerificationCreation verifierCreation(@RequestBody CreerExerciceRequest request) {
        return exerciceAdapter.verifierCreation(new CreerExerciceInput(request.annee()));
    }

    /**
     * Demande l'enregistrement de la résolution du CA qui approuve le budget
     * de l'exercice (US-BUD-102).
     *
     * <p>Formulaire multipart : numéro, date et résolution signée en PDF. Le
     * document est archivé dans la GED dès la soumission, pour que le
     * validateur le lise. Répond 202 : l'exercice ne passe « approuvé CA »
     * qu'après validation par un second utilisateur.</p>
     */
    @Operation(summary = "Soumettre l'approbation du budget par le Conseil d'Administration")
    @PreAuthorize("hasAuthority('INIT_APPROUVER_BUDGET_EXERCICE')")
    @PostMapping(value = "/{annee}/init_approuver", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<SubmissionOutput> initApprouver(@PathVariable int annee,
                                                          @Valid @ModelAttribute ApprouverExerciceRequest request) {
        return ResponseEntity.accepted().body(approuverExerciceUseCase.execute(
                new ApprouverExerciceInput(annee, request.reference(), request.dateResolution(), request.document())));
    }

    /**
     * Enregistre la décision exécutoire du Directeur Général (US-BUD-103) :
     * numéro, date et décision signée en PDF.
     *
     * <p>Sans maker-checker : l'exercice devient exécutoire aussitôt, et les
     * crédits de ses lignes s'ouvrent à la date de la décision. Répond 200
     * avec l'exercice et le total ouvert.</p>
     */
    @Operation(summary = "Rendre le budget exécutoire (décision du Directeur Général)")
    @PreAuthorize("hasAuthority('RENDRE_EXECUTOIRE_BUDGET_EXERCICE')")
    @PostMapping(value = "/{annee}/rendre_executoire", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public BudgetExecutoireOutput rendreExecutoire(@PathVariable int annee,
                                                   @Valid @ModelAttribute RendreExecutoireRequest request) {
        return rendreExecutoireUseCase.execute(
                new RendreExecutoireInput(annee, request.reference(), request.dateDecision(), request.document()));
    }

    /**
     * Télécharge une pièce de l'exercice archivée dans la GED : la résolution
     * du CA (en vigueur ou d'une demande en attente) ou la décision exécutoire.
     */
    @Operation(summary = "Télécharger une pièce d'un exercice budgétaire (résolution du CA, décision exécutoire)")
    @PreAuthorize("hasAuthority('GET_BUDGET_EXERCICE_INFO')")
    @GetMapping("/{annee}/documents/{documentId}")
    public ResponseEntity<byte[]> document(@PathVariable int annee, @PathVariable UUID documentId) {
        FichierExport fichier = telechargerDocumentExerciceUseCase.execute(new DocumentExerciceInput(annee, documentId));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(fichier.typeMime()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(fichier.nomFichier(), StandardCharsets.UTF_8).build().toString())
                .body(fichier.contenu());
    }

    /**
     * Valide ou rejette une demande.
     *
     * @param requestId identifiant de la <strong>demande</strong>, pas de l'exercice
     */
    @Operation(summary = "Valider ou rejeter une demande portant sur un exercice")
    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_BUDGET_EXERCICE')")
    @PostMapping("/validate_or_reject/{requestId}")
    @ResponseStatus(HttpStatus.OK)
    public void decider(@PathVariable UUID requestId, @Valid @RequestBody DeciderDemandeRequest request) {
        deciderDemandeExerciceUseCase.execute(
                new DeciderDemandeExerciceInput(requestId, request.decision(), request.notes()));
    }

    /** Demandes en attente que l'appelant peut trancher (les siennes exclues). */
    @Operation(summary = "Demandes sur les exercices en attente de décision")
    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_BUDGET_EXERCICE')")
    @GetMapping("/pending")
    @ResponseStatus(HttpStatus.OK)
    public PageRecord<DemandeBudgetaireOutput<ExerciceBudgetaireOutput>> demandesEnAttente(
            @PageableDefault(size = 20) Pageable pageable) {
        return listerDemandesExerciceEnAttenteUseCase.execute(pageable);
    }

    /** Exercices, du plus récent au plus ancien. */
    @Operation(summary = "Lister les exercices budgétaires")
    @PreAuthorize("hasAuthority('GET_BUDGET_EXERCICE_INFO')")
    @GetMapping
    @ResponseStatus(HttpStatus.OK)
    public PageRecord<ExerciceBudgetaireOutput> lister(@PageableDefault(size = 20) Pageable pageable) {
        return listerExercicesUseCase.execute(pageable);
    }

    /** Un exercice, désigné par son année. */
    @Operation(summary = "Consulter un exercice budgétaire")
    @PreAuthorize("hasAuthority('GET_BUDGET_EXERCICE_INFO')")
    @GetMapping("/{annee}")
    @ResponseStatus(HttpStatus.OK)
    public ExerciceBudgetaireOutput consulter(@PathVariable int annee) {
        return consulterExerciceUseCase.execute(annee);
    }
}
