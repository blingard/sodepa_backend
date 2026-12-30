package com.sodepa.erp.budgetaire.projet.presentation.rest;

import com.sodepa.erp.budgetaire.projet.application.TypeProposition;
import com.sodepa.erp.budgetaire.projet.application.inputs.DeclarerSansObjetInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.JoindreMaturationInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.LigneProposeeInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.LignePropositionInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.PropositionInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.RenvoyerPropositionInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.PropositionBudgetOutput;
import com.sodepa.erp.budgetaire.projet.application.outputs.PropositionResumeOutput;
import com.sodepa.erp.budgetaire.projet.application.outputs.RepriseExecutionOutput;
import com.sodepa.erp.budgetaire.projet.application.usecase.ConsulterPropositionUseCase;
import com.sodepa.erp.budgetaire.projet.application.usecase.DeclarerSansObjetUseCase;
import com.sodepa.erp.budgetaire.projet.application.usecase.EnregistrerLigneProposeeUseCase;
import com.sodepa.erp.budgetaire.projet.application.usecase.JoindreMaturationUseCase;
import com.sodepa.erp.budgetaire.projet.application.usecase.ListerPropositionsBudgetUseCase;
import com.sodepa.erp.budgetaire.projet.application.usecase.RenvoyerPropositionUseCase;
import com.sodepa.erp.budgetaire.projet.application.usecase.ReprendreExecutionUseCase;
import com.sodepa.erp.budgetaire.projet.application.usecase.SupprimerLigneProposeeUseCase;
import com.sodepa.erp.budgetaire.projet.application.usecase.TransmettrePropositionUseCase;
import com.sodepa.erp.budgetaire.projet.presentation.requests.LigneProposeeRequest;
import com.sodepa.erp.budgetaire.projet.presentation.requests.MotifProjetRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/** PPA budgétisés et avant-projets de budget (US-BUD-507, US-BUD-508, US-BUD-509). */
@RestController
@RequestMapping("/api/budget/campagnes/{annee}/propositions")
@RequiredArgsConstructor
@Tag(name = "Budget — propositions", description = "PPA budgétisés des programmes et avant-projets des unités")
public class PropositionRestController {

    private final ListerPropositionsBudgetUseCase listerPropositionsBudgetUseCase;
    private final ConsulterPropositionUseCase consulterPropositionUseCase;
    private final EnregistrerLigneProposeeUseCase enregistrerLigneProposeeUseCase;
    private final SupprimerLigneProposeeUseCase supprimerLigneProposeeUseCase;
    private final ReprendreExecutionUseCase reprendreExecutionUseCase;
    private final JoindreMaturationUseCase joindreMaturationUseCase;
    private final TransmettrePropositionUseCase transmettrePropositionUseCase;
    private final DeclarerSansObjetUseCase declarerSansObjetUseCase;
    private final RenvoyerPropositionUseCase renvoyerPropositionUseCase;

    @Operation(summary = "Lister les propositions attendues")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @GetMapping
    public List<PropositionResumeOutput> listerPropositions(@PathVariable Integer annee) {
        return listerPropositionsBudgetUseCase.execute(annee);
    }

    @Operation(summary = "Consulter une proposition")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @GetMapping("/{type}/{objetId}")
    public PropositionBudgetOutput consulterProposition(@PathVariable Integer annee, @PathVariable TypeProposition type,
                                                       @PathVariable UUID objetId) {
        return consulterPropositionUseCase.execute(new PropositionInput(annee, type, objetId));
    }

    /** Ouvert au chef du programme pour un PPA, à l'unité pour un avant-projet ; l'adaptateur contrôle l'habilitation. */
    @Operation(summary = "Proposer un montant")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @PostMapping("/{type}/{objetId}/lignes")
    public PropositionBudgetOutput ajouterLigneProposee(@PathVariable Integer annee, @PathVariable TypeProposition type,
                                                       @PathVariable UUID objetId,
                                                       @Valid @RequestBody LigneProposeeRequest request) {
        return enregistrerLigneProposeeUseCase.execute(new LigneProposeeInput(new PropositionInput(annee, type, objetId), null, request.volet(), request.structureId(),
                request.elementId(), request.natureId(), request.sourceId(), request.montant(), request.justification()));
    }

    /** Ouvert au chef du programme pour un PPA, à l'unité pour un avant-projet ; l'adaptateur contrôle l'habilitation. */
    @Operation(summary = "Modifier une ligne proposée")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @PutMapping("/{type}/{objetId}/lignes/{ligneId}")
    public PropositionBudgetOutput modifierLigneProposee(@PathVariable Integer annee, @PathVariable TypeProposition type,
                                                       @PathVariable UUID objetId, @PathVariable UUID ligneId,
                                                       @Valid @RequestBody LigneProposeeRequest request) {
        return enregistrerLigneProposeeUseCase.execute(new LigneProposeeInput(new PropositionInput(annee, type, objetId), ligneId, request.volet(), request.structureId(),
                request.elementId(), request.natureId(), request.sourceId(), request.montant(), request.justification()));
    }

    /** Ouvert au chef du programme pour un PPA, à l'unité pour un avant-projet ; l'adaptateur contrôle l'habilitation. */
    @Operation(summary = "Supprimer une ligne proposée")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @DeleteMapping("/{type}/{objetId}/lignes/{ligneId}")
    public PropositionBudgetOutput supprimerLigneProposee(@PathVariable Integer annee, @PathVariable TypeProposition type,
                                                       @PathVariable UUID objetId, @PathVariable UUID ligneId) {
        return supprimerLigneProposeeUseCase.execute(new LignePropositionInput(new PropositionInput(annee, type, objetId), ligneId));
    }

    /** Ouvert au chef du programme pour un PPA, à l'unité pour un avant-projet ; l'adaptateur contrôle l'habilitation. */
    @Operation(summary = "Reprendre l'exécution de l'exercice en cours comme base")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @PostMapping("/{type}/{objetId}/reprendre")
    public RepriseExecutionOutput reprendreExecution(@PathVariable Integer annee, @PathVariable TypeProposition type,
                                                       @PathVariable UUID objetId) {
        return reprendreExecutionUseCase.execute(new PropositionInput(annee, type, objetId));
    }

    /** Ouvert au chef du programme pour un PPA, à l'unité pour un avant-projet ; l'adaptateur contrôle l'habilitation. */
    @Operation(summary = "Joindre un élément de maturation : TDR, étude, devis")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @PostMapping(path = "/{type}/{objetId}/pieces", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public PropositionBudgetOutput joindreMaturation(@PathVariable Integer annee, @PathVariable TypeProposition type,
                                                       @PathVariable UUID objetId,
                                                       @RequestPart("document") MultipartFile document) {
        return joindreMaturationUseCase.execute(new JoindreMaturationInput(new PropositionInput(annee, type, objetId), document));
    }

    /** Ouvert au chef du programme pour un PPA, à l'unité pour un avant-projet ; l'adaptateur contrôle l'habilitation. */
    @Operation(summary = "Transmettre la proposition au groupe de travail")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @PostMapping("/{type}/{objetId}/transmettre")
    public PropositionBudgetOutput transmettreProposition(@PathVariable Integer annee, @PathVariable TypeProposition type,
                                                       @PathVariable UUID objetId) {
        return transmettrePropositionUseCase.execute(new PropositionInput(annee, type, objetId));
    }

    /** Ouvert au chef du programme, pour un PPA sans ligne ; l'adaptateur contrôle l'habilitation. */
    @Operation(summary = "Déclarer un PPA sans objet, avec un motif")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @PostMapping("/{type}/{objetId}/sans-objet")
    public PropositionBudgetOutput declarerSansObjet(@PathVariable Integer annee, @PathVariable TypeProposition type,
                                                     @PathVariable UUID objetId,
                                                     @Valid @RequestBody MotifProjetRequest request) {
        return declarerSansObjetUseCase.execute(new DeclarerSansObjetInput(new PropositionInput(annee, type, objetId), request.motif()));
    }

    /** Réservé au bureau du groupe de travail et au Service du Budget ; l'adaptateur le contrôle. */
    @Operation(summary = "Renvoyer une proposition transmise, avec un motif")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @PostMapping("/{type}/{objetId}/renvoyer")
    public PropositionBudgetOutput renvoyerProposition(@PathVariable Integer annee, @PathVariable TypeProposition type,
                                                       @PathVariable UUID objetId,
                                                       @Valid @RequestBody MotifProjetRequest request) {
        return renvoyerPropositionUseCase.execute(new RenvoyerPropositionInput(new PropositionInput(annee, type, objetId), request.motif()));
    }
}
