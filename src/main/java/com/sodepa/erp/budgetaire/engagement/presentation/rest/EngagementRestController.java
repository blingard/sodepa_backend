package com.sodepa.erp.budgetaire.engagement.presentation.rest;

import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.depense.presentation.requests.ImputationRequest;
import com.sodepa.erp.budgetaire.engagement.application.TypePiece;
import com.sodepa.erp.budgetaire.engagement.application.inputs.ControlerEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.CorrigerEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.EtablirEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.JoindrePieceInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.ListerEngagementsInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.PieceEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.RegleEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.RepriseInput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.RegleEngagementOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.RepriseOutput;
import com.sodepa.erp.budgetaire.engagement.application.usecase.ConsulterEngagementUseCase;
import com.sodepa.erp.budgetaire.engagement.application.usecase.ConsulterRegleEngagementUseCase;
import com.sodepa.erp.budgetaire.engagement.application.usecase.ControlerEngagementUseCase;
import com.sodepa.erp.budgetaire.engagement.application.usecase.CorrigerEngagementUseCase;
import com.sodepa.erp.budgetaire.engagement.application.usecase.EtablirEngagementUseCase;
import com.sodepa.erp.budgetaire.engagement.application.usecase.JoindrePieceEngagementUseCase;
import com.sodepa.erp.budgetaire.engagement.application.usecase.ListerEngagementsUseCase;
import com.sodepa.erp.budgetaire.engagement.application.usecase.ListerReprisesUseCase;
import com.sodepa.erp.budgetaire.engagement.application.usecase.RetirerPieceEngagementUseCase;
import com.sodepa.erp.budgetaire.engagement.application.usecase.TelechargerPieceEngagementUseCase;
import com.sodepa.erp.budgetaire.engagement.application.usecase.TransmettreEngagementUseCase;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatEngagement;
import com.sodepa.erp.budgetaire.engagement.presentation.requests.ControlerEngagementRequest;
import com.sodepa.erp.budgetaire.engagement.presentation.requests.CorrigerEngagementRequest;
import com.sodepa.erp.budgetaire.engagement.presentation.requests.EtablirEngagementRequest;
import com.sodepa.erp.budgetaire.etat.application.inputs.ExporterListeInput;
import com.sodepa.erp.budgetaire.etat.application.usecase.ExporterEngagementsUseCase;
import com.sodepa.erp.utils.PageRecord;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/** Bons d'engagement : établissement, dossier, annulation, édition (US-BUD-203 à 206, 210, 212, 213). */
@RestController
@RequestMapping("/api/budget/engagements")
@RequiredArgsConstructor
@Tag(name = "Budget — bons d'engagement", description = "Établissement, dossier, annulation et édition des bons d'engagement")
public class EngagementRestController {

    private final EtablirEngagementUseCase etablirEngagementUseCase;
    private final CorrigerEngagementUseCase corrigerEngagementUseCase;
    private final JoindrePieceEngagementUseCase joindrePieceEngagementUseCase;
    private final RetirerPieceEngagementUseCase retirerPieceEngagementUseCase;
    private final TelechargerPieceEngagementUseCase telechargerPieceEngagementUseCase;
    private final ControlerEngagementUseCase controlerEngagementUseCase;
    private final TransmettreEngagementUseCase transmettreEngagementUseCase;
    private final ListerEngagementsUseCase listerEngagementsUseCase;
    private final ExporterEngagementsUseCase exporterEngagementsUseCase;
    private final ConsulterEngagementUseCase consulterEngagementUseCase;
    private final ConsulterRegleEngagementUseCase consulterRegleEngagementUseCase;
    private final ListerReprisesUseCase listerReprisesUseCase;

    /** Formulaire multipart : la partie {@code engagement} (JSON) et la pièce d'origine, {@code document}, sauf depuis un visa. */
    @Operation(summary = "Établir un bon d'engagement")
    @PreAuthorize("hasAuthority('ETABLIR_BUDGET_ENGAGEMENT')")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public EngagementDetailOutput etablir(@Valid @RequestPart("engagement") EtablirEngagementRequest request,
                                          @RequestPart(value = "document", required = false) MultipartFile document) {
        return etablirEngagementUseCase.execute(new EtablirEngagementInput(request.visaId(), request.typeDepense(),
                request.referencePiece(), request.objet(), request.beneficiaire(), request.fournisseurId(),
                ImputationRequest.versImputations(request.imputations()), request.montantContrat(),
                request.reprises() == null ? List.of() : request.reprises().stream()
                        .map(p -> new RepriseInput(p.annee(), p.montant())).toList(), request.repriseId(),
                request.propositionId(), document));
    }

    @Operation(summary = "Lister les bons d'engagement")
    @PreAuthorize("hasAuthority('GET_BUDGET_ENGAGEMENT_INFO')")
    @GetMapping
    public PageRecord<EngagementOutput> lister(@RequestParam(required = false) UUID exerciceId,
                                               @RequestParam(required = false) UUID structureId,
                                               @RequestParam(required = false) TypeDepense typeDepense,
                                               @RequestParam(required = false) EtatEngagement etat,
                                               @RequestParam(required = false) String texte, Pageable pageable) {
        return listerEngagementsUseCase.execute(new ListerEngagementsInput(exerciceId, structureId, typeDepense, etat,
                texte, pageable));
    }

    /** Toutes les lignes de la liste filtrée, sans pagination. */
    @Operation(summary = "Exporter les bons d'engagement (XLSX ou PDF)")
    @PreAuthorize("hasAuthority('GET_BUDGET_ENGAGEMENT_INFO')")
    @GetMapping("/export")
    public ResponseEntity<byte[]> exporterEngagements(@RequestParam(required = false) UUID exerciceId,
                                                      @RequestParam(required = false) UUID structureId,
                                                      @RequestParam(required = false) TypeDepense typeDepense,
                                                      @RequestParam(required = false) EtatEngagement etat,
                                                      @RequestParam(required = false) String texte,
                                                      @RequestParam(required = false) FormatExport format) {
        return exporterEngagementsUseCase.execute(new ExporterListeInput<>(
                new ListerEngagementsInput(exerciceId, structureId, typeDepense, etat, texte, Pageable.unpaged()), format))
                .enReponse();
    }

    @Operation(summary = "Connaître le support, le circuit et les pièces d'une dépense")
    @PreAuthorize("hasAuthority('GET_BUDGET_ENGAGEMENT_INFO')")
    @GetMapping("/regles")
    public RegleEngagementOutput regle(@RequestParam TypeDepense typeDepense, @RequestParam UUID structureId,
                                       @RequestParam long montant) {
        return consulterRegleEngagementUseCase.execute(new RegleEngagementInput(typeDepense, structureId, montant));
    }

    @Operation(summary = "Lister les tranches de marchés à engager sur une année")
    @PreAuthorize("hasAuthority('GET_BUDGET_ENGAGEMENT_INFO')")
    @GetMapping("/reprises")
    public List<RepriseOutput> reprises(@RequestParam int annee) {
        return listerReprisesUseCase.execute(annee);
    }

    @Operation(summary = "Consulter un bon d'engagement")
    @PreAuthorize("hasAuthority('GET_BUDGET_ENGAGEMENT_INFO')")
    @GetMapping("/{id}")
    public EngagementDetailOutput consulter(@PathVariable UUID id) {
        return consulterEngagementUseCase.execute(id);
    }

    @Operation(summary = "Corriger l'objet ou le bénéficiaire d'un bon établi")
    @PreAuthorize("hasAuthority('ETABLIR_BUDGET_ENGAGEMENT')")
    @PutMapping("/{id}")
    public EngagementDetailOutput corriger(@PathVariable UUID id, @Valid @RequestBody CorrigerEngagementRequest request) {
        return corrigerEngagementUseCase.execute(new CorrigerEngagementInput(id, request.objet(), request.beneficiaire(),
                request.fournisseurId()));
    }

    @Operation(summary = "Joindre une pièce à un bon d'engagement")
    @PreAuthorize("hasAuthority('ETABLIR_BUDGET_ENGAGEMENT')")
    @PostMapping(value = "/{id}/pieces", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public EngagementDetailOutput joindrePiece(@PathVariable UUID id, @RequestParam TypePiece type,
                                               @RequestPart("document") MultipartFile document) {
        return joindrePieceEngagementUseCase.execute(new JoindrePieceInput(id, type, document));
    }

    @Operation(summary = "Télécharger une pièce d'un bon d'engagement")
    @PreAuthorize("hasAuthority('GET_BUDGET_ENGAGEMENT_INFO')")
    @GetMapping("/{id}/pieces/{pieceId}")
    public ResponseEntity<byte[]> telechargerPiece(@PathVariable UUID id, @PathVariable UUID pieceId) {
        return telechargerPieceEngagementUseCase.execute(new PieceEngagementInput(id, pieceId)).enReponse();
    }

    @Operation(summary = "Retirer une pièce d'un bon établi")
    @PreAuthorize("hasAuthority('ETABLIR_BUDGET_ENGAGEMENT')")
    @DeleteMapping("/{id}/pieces/{pieceId}")
    public EngagementDetailOutput retirerPiece(@PathVariable UUID id, @PathVariable UUID pieceId) {
        return retirerPieceEngagementUseCase.execute(new PieceEngagementInput(id, pieceId));
    }

    @Operation(summary = "Cocher la liste de contrôle a priori")
    @PreAuthorize("hasAuthority('ETABLIR_BUDGET_ENGAGEMENT')")
    @PutMapping("/{id}/controles")
    public EngagementDetailOutput controler(@PathVariable UUID id,
                                            @Valid @RequestBody ControlerEngagementRequest request) {
        return controlerEngagementUseCase.execute(new ControlerEngagementInput(id, request.pointsVerifies()));
    }

    /** 409 {@code DOSSIER_INCOMPLET} avec les {@code obstacles} s'il manque une pièce ou un contrôle. */
    @Operation(summary = "Transmettre un bon à la signature")
    @PreAuthorize("hasAuthority('ETABLIR_BUDGET_ENGAGEMENT')")
    @PostMapping("/{id}/transmettre")
    public EngagementDetailOutput transmettre(@PathVariable UUID id) {
        return transmettreEngagementUseCase.execute(id);
    }
}
