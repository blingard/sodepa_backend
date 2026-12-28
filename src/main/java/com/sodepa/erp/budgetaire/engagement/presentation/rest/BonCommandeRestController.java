package com.sodepa.erp.budgetaire.engagement.presentation.rest;

import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.depense.presentation.requests.MotifRequest;
import com.sodepa.erp.budgetaire.engagement.application.inputs.ListerBonsCommandeInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.MotifEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.BonCommandeOutput;
import com.sodepa.erp.budgetaire.engagement.application.usecase.AnnulerBonCommandeUseCase;
import com.sodepa.erp.budgetaire.engagement.application.usecase.ListerBonsCommandeUseCase;
import com.sodepa.erp.budgetaire.engagement.application.usecase.MettreEnDemeureUseCase;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatBonCommande;
import com.sodepa.erp.budgetaire.etat.application.inputs.ExporterListeInput;
import com.sodepa.erp.budgetaire.etat.application.usecase.ExporterBonsCommandeUseCase;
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

/** Bons de commande : suivi, mise en demeure, annulation (US-BUD-211, US-BUD-213). */
@RestController
@RequestMapping("/api/budget/bons-commande")
@RequiredArgsConstructor
@Tag(name = "Budget — bons de commande", description = "Suivi des bons de commande par le Service des Marchés")
public class BonCommandeRestController {

    private final ListerBonsCommandeUseCase listerBonsCommandeUseCase;
    private final ExporterBonsCommandeUseCase exporterBonsCommandeUseCase;
    private final MettreEnDemeureUseCase mettreEnDemeureUseCase;
    private final AnnulerBonCommandeUseCase annulerBonCommandeUseCase;

    @Operation(summary = "Lister les bons de commande")
    @PreAuthorize("hasAuthority('GET_BUDGET_ENGAGEMENT_INFO')")
    @GetMapping
    public PageRecord<BonCommandeOutput> lister(@RequestParam(required = false) EtatBonCommande etat, Pageable pageable) {
        return listerBonsCommandeUseCase.execute(new ListerBonsCommandeInput(etat, pageable));
    }

    /** Toutes les lignes de la liste filtrée, sans pagination. */
    @Operation(summary = "Exporter les bons de commande (XLSX ou PDF)")
    @PreAuthorize("hasAuthority('GET_BUDGET_ENGAGEMENT_INFO')")
    @GetMapping("/export")
    public ResponseEntity<byte[]> exporterBonsCommande(@RequestParam(required = false) EtatBonCommande etat,
                                                       @RequestParam(required = false) FormatExport format) {
        return exporterBonsCommandeUseCase.execute(new ExporterListeInput<>(
                new ListerBonsCommandeInput(etat, Pageable.unpaged()), format)).enReponse();
    }

    @Operation(summary = "Mettre un fournisseur en demeure")
    @PreAuthorize("hasAuthority('GERER_BUDGET_BON_COMMANDE')")
    @PostMapping("/{id}/mettre_en_demeure")
    public BonCommandeOutput mettreEnDemeure(@PathVariable UUID id) {
        return mettreEnDemeureUseCase.execute(id);
    }

    /** Le bon d'engagement lié est désengagé dans la même transaction. */
    @Operation(summary = "Annuler un bon de commande expiré")
    @PreAuthorize("hasAuthority('GERER_BUDGET_BON_COMMANDE')")
    @PostMapping("/{id}/annuler")
    public BonCommandeOutput annuler(@PathVariable UUID id, @Valid @RequestBody MotifRequest request) {
        return annulerBonCommandeUseCase.execute(new MotifEngagementInput(id, request.motif()));
    }
}
