package com.sodepa.erp.budgetaire.visa.presentation.rest;

import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.depense.presentation.requests.ImputationRequest;
import com.sodepa.erp.budgetaire.depense.presentation.requests.MotifRequest;
import com.sodepa.erp.budgetaire.etat.application.inputs.ExporterListeInput;
import com.sodepa.erp.budgetaire.etat.application.usecase.ExporterVisasUseCase;
import com.sodepa.erp.budgetaire.visa.application.inputs.DecisionVisaInput;
import com.sodepa.erp.budgetaire.visa.application.inputs.DemanderVisaInput;
import com.sodepa.erp.budgetaire.visa.application.inputs.ListerVisasInput;
import com.sodepa.erp.budgetaire.visa.application.outputs.VisaOutput;
import com.sodepa.erp.budgetaire.visa.application.usecase.AbandonnerVisaUseCase;
import com.sodepa.erp.budgetaire.visa.application.usecase.AutoriserDepenseUseCase;
import com.sodepa.erp.budgetaire.visa.application.usecase.ConsulterVisaUseCase;
import com.sodepa.erp.budgetaire.visa.application.usecase.DemanderVisaUseCase;
import com.sodepa.erp.budgetaire.visa.application.usecase.LibererVisaUseCase;
import com.sodepa.erp.budgetaire.visa.application.usecase.ListerVisasUseCase;
import com.sodepa.erp.budgetaire.visa.application.usecase.RefuserVisaUseCase;
import com.sodepa.erp.budgetaire.visa.application.usecase.TelechargerPieceVisaUseCase;
import com.sodepa.erp.budgetaire.visa.application.usecase.ViserUseCase;
import com.sodepa.erp.budgetaire.visa.infrastructure.entities.EtatVisa;
import com.sodepa.erp.budgetaire.visa.presentation.requests.DemanderVisaRequest;
import com.sodepa.erp.utils.PageRecord;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

/** Visas budgétaires : demande, mise de côté du crédit, libération (US-BUD-201, US-BUD-202). */
@RestController
@RequestMapping("/api/budget/visas")
@RequiredArgsConstructor
@Tag(name = "Budget — visas", description = "Visa des demandes et mise de côté du crédit")
public class VisaBudgetaireRestController {

    private final DemanderVisaUseCase demanderVisaUseCase;
    private final ViserUseCase viserUseCase;
    private final RefuserVisaUseCase refuserVisaUseCase;
    private final AutoriserDepenseUseCase autoriserDepenseUseCase;
    private final LibererVisaUseCase libererVisaUseCase;
    private final AbandonnerVisaUseCase abandonnerVisaUseCase;
    private final ListerVisasUseCase listerVisasUseCase;
    private final ExporterVisasUseCase exporterVisasUseCase;
    private final ConsulterVisaUseCase consulterVisaUseCase;
    private final TelechargerPieceVisaUseCase telechargerPieceVisaUseCase;

    /**
     * Demande de visa saisie dans le budget. Une demande d'acquisition fait la
     * sienne depuis le module Achats.
     *
     * <p>Formulaire multipart : la partie {@code demande} (JSON) et la pièce,
     * {@code document} (PDF, JPG ou PNG).</p>
     */
    @Operation(summary = "Demander le visa de TDR ou d'une fiche d'entretien")
    @PreAuthorize("hasAuthority('DEMANDER_BUDGET_VISA')")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public VisaOutput demander(@Valid @RequestPart("demande") DemanderVisaRequest request,
                               @RequestPart(value = "document", required = false) MultipartFile document) {
        return demanderVisaUseCase.execute(new DemanderVisaInput(request.typeDepense(), request.referencePiece(),
                request.objet(), request.usageVehicule(), ImputationRequest.versImputations(request.imputations()),
                document));
    }

    @Operation(summary = "Lister les visas et les mises de côté")
    @PreAuthorize("hasAuthority('GET_BUDGET_VISA_INFO')")
    @GetMapping
    public PageRecord<VisaOutput> lister(@RequestParam(required = false) UUID exerciceId,
                                         @RequestParam(required = false) UUID structureId,
                                         @RequestParam(required = false) TypeDepense typeDepense,
                                         @RequestParam(required = false) EtatVisa etat,
                                         @Parameter(description = "Mises de côté de plus de ce nombre de jours")
                                         @RequestParam(required = false) Integer plusDeJours,
                                         @RequestParam(required = false) String texte, Pageable pageable) {
        return listerVisasUseCase.execute(new ListerVisasInput(exerciceId, structureId, typeDepense, etat,
                plusDeJours, texte, pageable));
    }

    /** Toutes les lignes de la liste filtrée, sans pagination. */
    @Operation(summary = "Exporter les visas (XLSX ou PDF)")
    @PreAuthorize("hasAuthority('GET_BUDGET_VISA_INFO')")
    @GetMapping("/export")
    public ResponseEntity<byte[]> exporterVisas(@RequestParam(required = false) UUID exerciceId,
                                                @RequestParam(required = false) UUID structureId,
                                                @RequestParam(required = false) TypeDepense typeDepense,
                                                @RequestParam(required = false) EtatVisa etat,
                                                @RequestParam(required = false) Integer plusDeJours,
                                                @RequestParam(required = false) String texte,
                                                @RequestParam(required = false) FormatExport format) {
        return exporterVisasUseCase.execute(new ExporterListeInput<>(
                new ListerVisasInput(exerciceId, structureId, typeDepense, etat, plusDeJours, texte,
                        Pageable.unpaged()), format)).enReponse();
    }

    @Operation(summary = "Consulter un visa")
    @PreAuthorize("hasAuthority('GET_BUDGET_VISA_INFO')")
    @GetMapping("/{id}")
    public VisaOutput consulter(@PathVariable UUID id) {
        return consulterVisaUseCase.execute(id);
    }

    @Operation(summary = "Télécharger la pièce jointe à une demande de visa")
    @PreAuthorize("hasAuthority('GET_BUDGET_VISA_INFO')")
    @GetMapping("/{id}/document")
    public ResponseEntity<byte[]> document(@PathVariable UUID id) {
        return telechargerPieceVisaUseCase.execute(id).enReponse();
    }

    /** 409 {@code CREDIT_INSUFFISANT} avec le disponible sous {@code details}, si le crédit ne suffit pas. */
    @Operation(summary = "Viser une demande et mettre le crédit de côté")
    @PreAuthorize("hasAuthority('VISER_BUDGET')")
    @PostMapping("/{id}/viser")
    public VisaOutput viser(@PathVariable UUID id) {
        return viserUseCase.execute(id);
    }

    @Operation(summary = "Refuser un visa")
    @PreAuthorize("hasAuthority('VISER_BUDGET')")
    @PostMapping("/{id}/refuser")
    public VisaOutput refuser(@PathVariable UUID id, @Valid @RequestBody MotifRequest request) {
        return refuserVisaUseCase.execute(new DecisionVisaInput(id, request.motif()));
    }

    @Operation(summary = "Libérer le crédit mis de côté")
    @PreAuthorize("hasAnyAuthority('VISER_BUDGET', 'SIGNER_BUDGET_ENGAGEMENT_UNITE')")
    @PostMapping("/{id}/liberer")
    public VisaOutput liberer(@PathVariable UUID id, @Valid @RequestBody MotifRequest request) {
        return libererVisaUseCase.execute(new DecisionVisaInput(id, request.motif()));
    }

    @Operation(summary = "Abandonner sa demande de visa")
    @PreAuthorize("hasAuthority('DEMANDER_BUDGET_VISA')")
    @PostMapping("/{id}/abandonner")
    public VisaOutput abandonner(@PathVariable UUID id, @Valid @RequestBody MotifRequest request) {
        return abandonnerVisaUseCase.execute(new DecisionVisaInput(id, request.motif()));
    }

    @Operation(summary = "Autoriser une réparation ou une étude visée (Directeur Général)")
    @PreAuthorize("hasAuthority('AUTORISER_BUDGET_DEPENSE')")
    @PostMapping("/{id}/autoriser")
    public VisaOutput autoriser(@PathVariable UUID id) {
        return autoriserDepenseUseCase.execute(id);
    }
}
