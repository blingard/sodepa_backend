package com.sodepa.erp.budgetaire.recette.presentation.rest;

import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.depense.presentation.requests.MotifRequest;
import com.sodepa.erp.budgetaire.etat.application.inputs.ExporterListeInput;
import com.sodepa.erp.budgetaire.etat.application.usecase.ExporterEncaissementsUseCase;
import com.sodepa.erp.budgetaire.recette.application.inputs.AnnulerEncaissementInput;
import com.sodepa.erp.budgetaire.recette.application.inputs.ConstaterEncaissementInput;
import com.sodepa.erp.budgetaire.recette.application.inputs.FicheRecettesInput;
import com.sodepa.erp.budgetaire.recette.application.inputs.ImputerEncaissementInput;
import com.sodepa.erp.budgetaire.recette.application.inputs.ListerEncaissementsInput;
import com.sodepa.erp.budgetaire.recette.application.inputs.RapprochementInput;
import com.sodepa.erp.budgetaire.recette.application.outputs.EncaissementOutput;
import com.sodepa.erp.budgetaire.recette.application.outputs.FicheRecettesOutput;
import com.sodepa.erp.budgetaire.recette.application.outputs.RapprochementOutput;
import com.sodepa.erp.budgetaire.recette.application.usecase.AnnulerEncaissementUseCase;
import com.sodepa.erp.budgetaire.recette.application.usecase.ConstaterEncaissementUseCase;
import com.sodepa.erp.budgetaire.recette.application.usecase.ConsulterFicheRecettesUseCase;
import com.sodepa.erp.budgetaire.recette.application.usecase.ConsulterRapprochementUseCase;
import com.sodepa.erp.budgetaire.recette.application.usecase.ExporterFicheRecettesUseCase;
import com.sodepa.erp.budgetaire.recette.application.usecase.ExporterRapprochementUseCase;
import com.sodepa.erp.budgetaire.recette.application.usecase.ImputerEncaissementUseCase;
import com.sodepa.erp.budgetaire.recette.application.usecase.ListerEncaissementsUseCase;
import com.sodepa.erp.budgetaire.recette.infrastructure.entities.EtatEncaissement;
import com.sodepa.erp.budgetaire.recette.presentation.requests.ConstaterEncaissementRequest;
import com.sodepa.erp.budgetaire.recette.presentation.requests.ImputerEncaissementRequest;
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

/** Encaissements, fiche mensuelle des recettes et rapprochement (US-BUD-401, US-BUD-402). */
@RestController
@RequestMapping("/api/budget/recettes")
@RequiredArgsConstructor
@Tag(name = "Budget — recettes", description = "Encaissements imputés, fiche mensuelle et rapprochement")
public class RecetteRestController {

    private final ConstaterEncaissementUseCase constaterEncaissementUseCase;
    private final ImputerEncaissementUseCase imputerEncaissementUseCase;
    private final AnnulerEncaissementUseCase annulerEncaissementUseCase;
    private final ListerEncaissementsUseCase listerEncaissementsUseCase;
    private final ExporterEncaissementsUseCase exporterEncaissementsUseCase;
    private final ConsulterFicheRecettesUseCase consulterFicheRecettesUseCase;
    private final ExporterFicheRecettesUseCase exporterFicheRecettesUseCase;
    private final ConsulterRapprochementUseCase consulterRapprochementUseCase;
    private final ExporterRapprochementUseCase exporterRapprochementUseCase;

    /**
     * Le même encaissement renvoyé rend le même résultat, sans effet. Sans
     * ligne de produits évidente, il est accepté et rendu « à imputer ».
     */
    @Operation(summary = "Enregistrer un encaissement")
    @PreAuthorize("hasAuthority('CONSTATER_BUDGET_ENCAISSEMENT')")
    @PostMapping("/encaissements")
    public EncaissementOutput constater(@Valid @RequestBody ConstaterEncaissementRequest request) {
        return constaterEncaissementUseCase.execute(new ConstaterEncaissementInput(request.cle(), request.structureId(),
                null, request.natureId(), request.nature(), request.montant(), request.dateEncaissement(),
                request.lieu(), request.reference(), request.payeur()));
    }

    @Operation(summary = "Imputer un encaissement en attente, ou changer sa ligne")
    @PreAuthorize("hasAuthority('IMPUTER_BUDGET_ENCAISSEMENT')")
    @PostMapping("/encaissements/{id}/imputer")
    public EncaissementOutput imputer(@PathVariable UUID id, @Valid @RequestBody ImputerEncaissementRequest request) {
        return imputerEncaissementUseCase.execute(new ImputerEncaissementInput(id, request.ligneId()));
    }

    @Operation(summary = "Annuler un encaissement enregistré par erreur")
    @PreAuthorize("hasAuthority('IMPUTER_BUDGET_ENCAISSEMENT')")
    @PostMapping("/encaissements/{id}/annuler")
    public EncaissementOutput annuler(@PathVariable UUID id, @Valid @RequestBody MotifRequest request) {
        return annulerEncaissementUseCase.execute(new AnnulerEncaissementInput(id, request.motif()));
    }

    @Operation(summary = "Lister les encaissements")
    @PreAuthorize("hasAuthority('GET_BUDGET_RECETTE_INFO')")
    @GetMapping("/encaissements")
    public PageRecord<EncaissementOutput> lister(@RequestParam(required = false) Integer annee,
                                                 @RequestParam(required = false) Integer mois,
                                                 @RequestParam(required = false) UUID structureId,
                                                 @RequestParam(required = false) EtatEncaissement etat,
                                                 @RequestParam(required = false) String texte, Pageable pageable) {
        return listerEncaissementsUseCase.execute(
                new ListerEncaissementsInput(annee, mois, structureId, etat, texte, pageable));
    }

    @Operation(summary = "Exporter les encaissements (XLSX ou PDF)")
    @PreAuthorize("hasAuthority('GET_BUDGET_RECETTE_INFO')")
    @GetMapping("/encaissements/export")
    public ResponseEntity<byte[]> exporterEncaissements(@RequestParam(required = false) Integer annee,
                                                        @RequestParam(required = false) Integer mois,
                                                        @RequestParam(required = false) UUID structureId,
                                                        @RequestParam(required = false) EtatEncaissement etat,
                                                        @RequestParam(required = false) String texte,
                                                        @RequestParam(required = false) FormatExport format) {
        return exporterEncaissementsUseCase.execute(new ExporterListeInput<>(new ListerEncaissementsInput(annee, mois,
                structureId, etat, texte, Pageable.unpaged()), format)).enReponse();
    }

    @Operation(summary = "Fiche mensuelle des recettes")
    @PreAuthorize("hasAuthority('GET_BUDGET_RECETTE_INFO')")
    @GetMapping("/fiche")
    public FicheRecettesOutput consulterFiche(@RequestParam Integer annee, @RequestParam Integer mois,
                                              @RequestParam(required = false) UUID structureId) {
        return consulterFicheRecettesUseCase.execute(new FicheRecettesInput(annee, mois, structureId));
    }

    @Operation(summary = "Exporter la fiche mensuelle des recettes (XLSX ou PDF)")
    @PreAuthorize("hasAuthority('GET_BUDGET_RECETTE_INFO')")
    @GetMapping("/fiche/export")
    public ResponseEntity<byte[]> exporterFiche(@RequestParam Integer annee, @RequestParam Integer mois,
                                                @RequestParam(required = false) UUID structureId,
                                                @RequestParam(required = false) FormatExport format) {
        return exporterFicheRecettesUseCase.execute(new ExporterListeInput<>(
                new FicheRecettesInput(annee, mois, structureId), format)).enReponse();
    }

    @Operation(summary = "Rapprochement du mois entre budget, trésorerie et comptabilité")
    @PreAuthorize("hasAuthority('GET_BUDGET_RAPPROCHEMENT')")
    @GetMapping("/rapprochement")
    public RapprochementOutput consulterRapprochement(@RequestParam Integer annee, @RequestParam Integer mois) {
        return consulterRapprochementUseCase.execute(new RapprochementInput(annee, mois));
    }

    @Operation(summary = "Exporter le rapprochement du mois (XLSX ou PDF)")
    @PreAuthorize("hasAuthority('GET_BUDGET_RAPPROCHEMENT')")
    @GetMapping("/rapprochement/export")
    public ResponseEntity<byte[]> exporterRapprochement(@RequestParam Integer annee, @RequestParam Integer mois,
                                                        @RequestParam(required = false) FormatExport format) {
        return exporterRapprochementUseCase.execute(new ExporterListeInput<>(new RapprochementInput(annee, mois),
                format)).enReponse();
    }
}
