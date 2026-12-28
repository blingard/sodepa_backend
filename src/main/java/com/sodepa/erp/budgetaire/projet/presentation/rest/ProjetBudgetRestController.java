package com.sodepa.erp.budgetaire.projet.presentation.rest;

import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import com.sodepa.erp.budgetaire.projet.application.inputs.ArbitrerInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.ExporterProjetInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.FixerPlafondInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.LigneProjetInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.ListerLignesProjetInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.MotifProjetInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.ProjetInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.LigneProjetDetailOutput;
import com.sodepa.erp.budgetaire.projet.application.outputs.LigneProjetOutput;
import com.sodepa.erp.budgetaire.projet.application.outputs.ProjetBudgetOutput;
import com.sodepa.erp.budgetaire.projet.application.outputs.ProjetResumeOutput;
import com.sodepa.erp.budgetaire.projet.application.usecase.ArbitrerLigneUseCase;
import com.sodepa.erp.budgetaire.projet.application.usecase.CloreDebatsUseCase;
import com.sodepa.erp.budgetaire.projet.application.usecase.ConsoliderProjetUseCase;
import com.sodepa.erp.budgetaire.projet.application.usecase.ConsulterLigneProjetUseCase;
import com.sodepa.erp.budgetaire.projet.application.usecase.ConsulterProjetUseCase;
import com.sodepa.erp.budgetaire.projet.application.usecase.ExporterProjetUseCase;
import com.sodepa.erp.budgetaire.projet.application.usecase.FixerPlafondUseCase;
import com.sodepa.erp.budgetaire.projet.application.usecase.ListerLignesProjetUseCase;
import com.sodepa.erp.budgetaire.projet.application.usecase.ListerProjetsUseCase;
import com.sodepa.erp.budgetaire.projet.application.usecase.RefuserProjetUseCase;
import com.sodepa.erp.budgetaire.projet.application.usecase.ValiderProjetParLeGroupeUseCase;
import com.sodepa.erp.budgetaire.projet.application.usecase.ValiderProjetUseCase;
import com.sodepa.erp.budgetaire.projet.presentation.requests.ArbitrerRequest;
import com.sodepa.erp.budgetaire.projet.presentation.requests.FixerPlafondRequest;
import com.sodepa.erp.budgetaire.projet.presentation.requests.MotifProjetRequest;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Projet de budget : consolidation, débats et validation interne (US-BUD-510, US-BUD-511, US-BUD-512). */
@RestController
@RequestMapping("/api/budget/campagnes/{annee}/projets")
@RequiredArgsConstructor
@Tag(name = "Budget — projet de budget", description = "Consolidation, débats budgétaires et validation interne")
public class ProjetBudgetRestController {

    private final ListerProjetsUseCase listerProjetsUseCase;
    private final ConsoliderProjetUseCase consoliderProjetUseCase;
    private final ConsulterProjetUseCase consulterProjetUseCase;
    private final ListerLignesProjetUseCase listerLignesProjetUseCase;
    private final ConsulterLigneProjetUseCase consulterLigneProjetUseCase;
    private final ExporterProjetUseCase exporterProjetUseCase;
    private final ArbitrerLigneUseCase arbitrerLigneUseCase;
    private final FixerPlafondUseCase fixerPlafondUseCase;
    private final CloreDebatsUseCase cloreDebatsUseCase;
    private final ValiderProjetParLeGroupeUseCase validerProjetParLeGroupeUseCase;
    private final ValiderProjetUseCase validerProjetUseCase;
    private final RefuserProjetUseCase refuserProjetUseCase;

    @Operation(summary = "Lister les projets de budget")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @GetMapping
    public List<ProjetResumeOutput> listerProjets(@PathVariable Integer annee) {
        return listerProjetsUseCase.execute(annee);
    }

    @Operation(summary = "Consolider les propositions transmises")
    @PreAuthorize("hasAuthority('CONSOLIDER_BUDGET_PROJET')")
    @PostMapping
    public ProjetBudgetOutput consoliderProjet(@PathVariable Integer annee) {
        return consoliderProjetUseCase.execute(annee);
    }

    @Operation(summary = "Consulter un projet de budget")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @GetMapping("/{numero}")
    public ProjetBudgetOutput consulterProjet(@PathVariable Integer annee, @PathVariable int numero) {
        return consulterProjetUseCase.execute(new ProjetInput(annee, numero));
    }

    @Operation(summary = "Lister les lignes d'un projet de budget")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @GetMapping("/{numero}/lignes")
    public PageRecord<LigneProjetOutput> listerLignesProjet(@PathVariable Integer annee, @PathVariable int numero,
                                                          @RequestParam(required = false) UUID structureId,
                                                          @RequestParam(required = false) UUID programmeId,
                                                          @RequestParam(required = false) SectionBudgetaire section,
                                                          @RequestParam(defaultValue = "false") boolean arbitrees,
                                                          @RequestParam(required = false) String recherche,
                                                          Pageable pageable) {
        return listerLignesProjetUseCase.execute(new ListerLignesProjetInput(annee, numero, structureId, programmeId,
                section, arbitrees, recherche, pageable));
    }

    @Operation(summary = "Consulter les origines et les arbitrages d'une ligne")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @GetMapping("/{numero}/lignes/{ligneId}")
    public LigneProjetDetailOutput consulterLigneProjet(@PathVariable Integer annee, @PathVariable int numero, @PathVariable UUID ligneId) {
        return consulterLigneProjetUseCase.execute(new LigneProjetInput(annee, numero, ligneId));
    }

    /** Réservé au groupe de travail et au chef du programme de la ligne ; l'adaptateur le contrôle. */
    @Operation(summary = "Arbitrer une ligne")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @PutMapping("/{numero}/lignes/{ligneId}")
    public LigneProjetDetailOutput arbitrerLigne(@PathVariable Integer annee, @PathVariable int numero, @PathVariable UUID ligneId,
                                                 @Valid @RequestBody ArbitrerRequest request) {
        return arbitrerLigneUseCase.execute(new ArbitrerInput(annee, numero, ligneId, request.montant(),
                request.commentaire()));
    }

    /** Réservé au bureau du groupe de travail et au Service du Budget ; l'adaptateur le contrôle. */
    @Operation(summary = "Fixer ou retirer le plafond d'un programme ou d'une structure")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @PutMapping("/plafonds")
    public void fixerPlafond(@PathVariable Integer annee, @Valid @RequestBody FixerPlafondRequest request) {
        fixerPlafondUseCase.execute(new FixerPlafondInput(annee, request.programmeId(), request.structureId(),
                request.montant()));
    }

    /** Réservé au président et au secrétaire du groupe de travail ; l'adaptateur contrôle ce rôle. */
    @Operation(summary = "Clore les débats : les montants arbitrés sont retenus")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @PostMapping("/{numero}/clore-debats")
    public ProjetBudgetOutput cloreDebats(@PathVariable Integer annee, @PathVariable int numero) {
        return cloreDebatsUseCase.execute(new ProjetInput(annee, numero));
    }

    /** Réservé au président et au secrétaire du groupe de travail ; l'adaptateur contrôle ce rôle. */
    @Operation(summary = "Valider le projet au nom du groupe de travail")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @PostMapping("/{numero}/valider-groupe")
    public ProjetBudgetOutput validerProjetParLeGroupe(@PathVariable Integer annee, @PathVariable int numero) {
        return validerProjetParLeGroupeUseCase.execute(new ProjetInput(annee, numero));
    }

    @Operation(summary = "Valider le projet en interne : ses lignes deviennent celles de l'exercice")
    @PreAuthorize("hasAuthority('VALIDER_BUDGET_PROJET')")
    @PostMapping("/{numero}/valider")
    public ProjetBudgetOutput validerProjet(@PathVariable Integer annee, @PathVariable int numero) {
        return validerProjetUseCase.execute(new ProjetInput(annee, numero));
    }

    @Operation(summary = "Refuser le projet, avec un motif")
    @PreAuthorize("hasAuthority('VALIDER_BUDGET_PROJET')")
    @PostMapping("/{numero}/refuser")
    public ProjetBudgetOutput refuserProjet(@PathVariable Integer annee, @PathVariable int numero,
                                            @Valid @RequestBody MotifProjetRequest request) {
        return refuserProjetUseCase.execute(new MotifProjetInput(annee, numero, request.motif()));
    }

    @Operation(summary = "Exporter le projet de budget en Excel ou en PDF")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @GetMapping("/{numero}/export")
    public ResponseEntity<byte[]> exporterProjet(@PathVariable Integer annee, @PathVariable int numero, @RequestParam FormatExport format) {
        return exporterProjetUseCase.execute(new ExporterProjetInput(annee, numero, format)).enReponse();
    }
}
