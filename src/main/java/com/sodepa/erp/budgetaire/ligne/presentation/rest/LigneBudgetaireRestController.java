package com.sodepa.erp.budgetaire.ligne.presentation.rest;

import com.sodepa.erp.budgetaire.commun.ChangerEtatInput;
import com.sodepa.erp.budgetaire.commun.ChangerEtatRequest;
import com.sodepa.erp.budgetaire.commun.DeciderDemandeInput;
import com.sodepa.erp.budgetaire.commun.DeciderDemandeRequest;
import com.sodepa.erp.budgetaire.commun.DemandeBudgetaireOutput;
import com.sodepa.erp.budgetaire.ligne.application.inputs.CreerLigneInput;
import com.sodepa.erp.budgetaire.ligne.application.inputs.ListerLignesInput;
import com.sodepa.erp.budgetaire.ligne.application.inputs.ModifierLigneInput;
import com.sodepa.erp.budgetaire.ligne.application.outputs.LigneBudgetaireOutput;
import com.sodepa.erp.budgetaire.ligne.application.outputs.TotalSectionOutput;
import com.sodepa.erp.budgetaire.ligne.application.usecase.ConsulterLigneUseCase;
import com.sodepa.erp.budgetaire.ligne.application.usecase.CreerLigneUseCase;
import com.sodepa.erp.budgetaire.ligne.application.usecase.DeciderDemandeLigneUseCase;
import com.sodepa.erp.budgetaire.ligne.application.usecase.ListerDemandesLigneEnAttenteUseCase;
import com.sodepa.erp.budgetaire.ligne.application.usecase.ListerLignesUseCase;
import com.sodepa.erp.budgetaire.ligne.application.usecase.ModifierLigneUseCase;
import com.sodepa.erp.budgetaire.ligne.application.usecase.SupprimerLigneUseCase;
import com.sodepa.erp.budgetaire.ligne.application.usecase.TotaliserLignesUseCase;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.budgetaire.ligne.presentation.requests.CreerLigneRequest;
import com.sodepa.erp.budgetaire.ligne.presentation.requests.ModifierLigneRequest;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.share.doublons.VerificationCreation;
import com.sodepa.erp.utils.PageRecord;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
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

import java.util.List;
import java.util.UUID;

/**
 * Lignes budgétaires : exercice × structure × élément × nature, avec leur
 * source et leurs montants (F-BUD-026, US-BUD-109).
 *
 * <p>Aucune logique ici : chaque route convertit sa requête et délègue à
 * {@code LigneBudgetaireAdapter}. Toute écriture répond 202.</p>
 */
@RestController
@RequestMapping("/api/budget/lignes")
@RequiredArgsConstructor
@Tag(name = "Budget — lignes budgétaires", description = "Lignes d'un exercice et leurs montants")
public class LigneBudgetaireRestController {

    private final CreerLigneUseCase creerLigneUseCase;
    private final ModifierLigneUseCase modifierLigneUseCase;
    private final SupprimerLigneUseCase supprimerLigneUseCase;
    private final DeciderDemandeLigneUseCase deciderDemandeLigneUseCase;
    private final ListerLignesUseCase listerLignesUseCase;
    private final ConsulterLigneUseCase consulterLigneUseCase;
    private final ListerDemandesLigneEnAttenteUseCase listerDemandesLigneEnAttenteUseCase;
    private final TotaliserLignesUseCase totaliserLignesUseCase;
    private final LigneBudgetaireAdapter ligneAdapter;

    /** Demande la création d'une ligne dans un exercice en préparation. */
    @Operation(summary = "Soumettre la création d'une ligne budgétaire")
    @PreAuthorize("hasAuthority('INIT_CREATE_BUDGET_LIGNE')")
    @PostMapping("/init_create")
    public ResponseEntity<SubmissionOutput> initCreer(@Valid @RequestBody CreerLigneRequest request) {
        return ResponseEntity.accepted().body(creerLigneUseCase.execute(new CreerLigneInput(request.exerciceId(),
                request.structureId(), request.elementId(), request.natureId(), request.sourceId(),
                request.creditInitial())));
    }

    /**
     * Contrôle une création sans rien écrire : dimensions, source ou crédit
     * refusés, combinaison déjà budgétée ou en attente de l'être.
     */
    @Operation(summary = "Vérifier une création de ligne budgétaire, sans rien écrire")
    @PreAuthorize("hasAuthority('INIT_CREATE_BUDGET_LIGNE')")
    @PostMapping("/verifier-creation")
    public VerificationCreation verifierCreation(@RequestBody CreerLigneRequest request) {
        return ligneAdapter.verifierCreation(new CreerLigneInput(request.exerciceId(), request.structureId(),
                request.elementId(), request.natureId(), request.sourceId(), request.creditInitial()));
    }

    /** Demande le changement du crédit ou de la source, tant que l'exercice est en préparation. */
    @Operation(summary = "Soumettre la modification d'une ligne budgétaire")
    @PreAuthorize("hasAuthority('INIT_UPDATE_BUDGET_LIGNE')")
    @PostMapping("/{id}/init_update")
    public ResponseEntity<SubmissionOutput> initModifier(@PathVariable UUID id,
                                                         @Valid @RequestBody ModifierLigneRequest request) {
        return ResponseEntity.accepted().body(modifierLigneUseCase.execute(
                new ModifierLigneInput(id, request.sourceId(), request.creditInitial())));
    }

    /** Demande la suppression, tant que l'exercice est en préparation ; le corps et le motif sont facultatifs. */
    @Operation(summary = "Soumettre la suppression d'une ligne budgétaire")
    @PreAuthorize("hasAuthority('INIT_UPDATE_BUDGET_LIGNE')")
    @PostMapping("/{id}/init_delete")
    public ResponseEntity<SubmissionOutput> initSupprimer(
            @PathVariable UUID id, @Valid @RequestBody(required = false) ChangerEtatRequest request) {
        return ResponseEntity.accepted().body(supprimerLigneUseCase.execute(
                new ChangerEtatInput(id, request == null ? null : request.motif())));
    }

    /**
     * Valide ou rejette une demande.
     *
     * @param requestId identifiant de la <strong>demande</strong>, pas de la ligne
     */
    @Operation(summary = "Valider ou rejeter une demande portant sur une ligne budgétaire")
    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_BUDGET_LIGNE')")
    @PostMapping("/validate_or_reject/{requestId}")
    @ResponseStatus(HttpStatus.OK)
    public void decider(@PathVariable UUID requestId, @Valid @RequestBody DeciderDemandeRequest request) {
        deciderDemandeLigneUseCase.execute(new DeciderDemandeInput(requestId, request.decision(), request.notes()));
    }

    /** Demandes en attente que l'appelant peut trancher (les siennes exclues). */
    @Operation(summary = "Demandes sur les lignes budgétaires en attente de décision")
    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_BUDGET_LIGNE')")
    @GetMapping("/pending")
    @ResponseStatus(HttpStatus.OK)
    public PageRecord<DemandeBudgetaireOutput<LigneBudgetaireOutput>> demandesEnAttente(
            @PageableDefault(size = 20) Pageable pageable) {
        return listerDemandesLigneEnAttenteUseCase.execute(pageable);
    }

    /** Lignes d'un exercice, triées par élément, structure puis nature. */
    @Operation(summary = "Lister les lignes budgétaires d'un exercice")
    @PreAuthorize("hasAuthority('GET_BUDGET_LIGNE_INFO')")
    @GetMapping
    @ResponseStatus(HttpStatus.OK)
    public PageRecord<LigneBudgetaireOutput> lister(@PageableDefault(size = 20) Pageable pageable,
                                                    @RequestParam UUID exerciceId,
                                                    @RequestParam(required = false) UUID structureId,
                                                    @RequestParam(required = false) UUID elementId,
                                                    @RequestParam(required = false) UUID natureId,
                                                    @RequestParam(required = false) UUID sourceId,
                                                    @RequestParam(required = false) SectionBudgetaire section) {
        return listerLignesUseCase.execute(new ListerLignesInput(pageable, exerciceId, structureId, elementId, natureId,
                sourceId, section));
    }

    /**
     * Sélecteur des imputations : lignes des exercices non clos dont les
     * codes ou libellés contiennent la recherche (normalisée), au plus 50.
     * Ouvert à qui saisit une imputation (demande d'achat, dossier, dépense
     * de régie) : sans la liste, il l'écrirait en texte libre (US-BUD-241).
     * {@code reference} est la forme « élément × nature » acceptée par le
     * contrôle des saisies.
     */
    @Operation(summary = "Rechercher les lignes budgétaires imputables pour une saisie (achats, régies)")
    @PreAuthorize("hasAnyAuthority('LISTER_LIGNES_IMPUTABLES', 'CREATE_EXPRESSION', 'UPDATE_EXPRESSION', "
            + "'CREATE_FOLDER', 'ENGAGE_BUDGET', 'CREATE_DEPENSE_REGIE')")
    @GetMapping("/imputables")
    @ResponseStatus(HttpStatus.OK)
    public List<com.sodepa.erp.budgetaire.ligne.application.LignesImputables.LigneImputable> lignesImputables(
            @RequestParam(required = false) String recherche) {
        return ligneAdapter.lignesImputables(recherche);
    }

    /** Nombre de lignes et crédit initial cumulé par section et par sens, avec les filtres de la liste. */
    @Operation(summary = "Totaliser les lignes budgétaires d'un exercice par section et par sens")
    @PreAuthorize("hasAuthority('GET_BUDGET_LIGNE_INFO')")
    @GetMapping("/totaux")
    @ResponseStatus(HttpStatus.OK)
    public List<TotalSectionOutput> totaliser(@RequestParam UUID exerciceId,
                                              @RequestParam(required = false) UUID structureId,
                                              @RequestParam(required = false) UUID elementId,
                                              @RequestParam(required = false) UUID natureId,
                                              @RequestParam(required = false) UUID sourceId,
                                              @RequestParam(required = false) SectionBudgetaire section) {
        return totaliserLignesUseCase.execute(new ListerLignesInput(null, exerciceId, structureId, elementId, natureId,
                sourceId, section));
    }

    /** Fiche d'une ligne : crédit initial, crédit ouvert, mis de côté, engagé, liquidé, payé et disponible. */
    @Operation(summary = "Consulter une ligne budgétaire")
    @PreAuthorize("hasAuthority('GET_BUDGET_LIGNE_INFO')")
    @GetMapping("/{id}")
    @ResponseStatus(HttpStatus.OK)
    public LigneBudgetaireOutput consulter(@PathVariable UUID id) {
        return consulterLigneUseCase.execute(id);
    }
}
