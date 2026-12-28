package com.sodepa.erp.budgetaire.liquidation.presentation.rest;

import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.depense.presentation.requests.ImputationRequest;
import com.sodepa.erp.budgetaire.engagement.application.TypePiece;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.etat.application.inputs.ExporterListeInput;
import com.sodepa.erp.budgetaire.etat.application.usecase.ExporterLiquidationsUseCase;
import com.sodepa.erp.budgetaire.liquidation.application.inputs.ComplementInput;
import com.sodepa.erp.budgetaire.liquidation.application.inputs.LiquiderInput;
import com.sodepa.erp.budgetaire.liquidation.application.inputs.ListerLiquidationsInput;
import com.sodepa.erp.budgetaire.liquidation.application.outputs.LiquidationOutput;
import com.sodepa.erp.budgetaire.liquidation.application.usecase.CompleterEngagementUseCase;
import com.sodepa.erp.budgetaire.liquidation.application.usecase.LiquiderEngagementUseCase;
import com.sodepa.erp.budgetaire.liquidation.application.usecase.ListerLiquidationsUseCase;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.entities.EtatLiquidation;
import com.sodepa.erp.budgetaire.liquidation.presentation.requests.ComplementRequest;
import com.sodepa.erp.budgetaire.liquidation.presentation.requests.LiquiderRequest;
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

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Liquidations et engagements complémentaires (US-BUD-214, US-BUD-215). */
@RestController
@RequestMapping("/api/budget")
@RequiredArgsConstructor
@Tag(name = "Budget — liquidations", description = "Constat de ce que la SODEPA doit sur un bon d'engagement")
public class LiquidationRestController {

    private final LiquiderEngagementUseCase liquiderEngagementUseCase;
    private final CompleterEngagementUseCase completerEngagementUseCase;
    private final ListerLiquidationsUseCase listerLiquidationsUseCase;
    private final ExporterLiquidationsUseCase exporterLiquidationsUseCase;

    /**
     * Formulaire multipart : la partie {@code liquidation} (JSON) et les pièces
     * qui prouvent la dépense. 409 {@code PIECES_DE_LIQUIDATION_MANQUANTES} les
     * nomme s'il en manque. Une facture plus élevée que le bon est liquidée à
     * hauteur de l'engagé ; le reste revient sous {@code montantEnAttente}.
     */
    @Operation(summary = "Liquider un bon d'engagement")
    @PreAuthorize("hasAuthority('LIQUIDER_BUDGET_ENGAGEMENT')")
    @PostMapping(value = "/engagements/{id}/liquidations", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public LiquidationOutput liquider(@PathVariable UUID id, @Valid @RequestPart("liquidation") LiquiderRequest request,
                                      @RequestPart(value = "facture", required = false) MultipartFile facture,
                                      @RequestPart(value = "serviceFait", required = false) MultipartFile serviceFait,
                                      @RequestPart(value = "pvReception", required = false) MultipartFile pvReception,
                                      @RequestPart(value = "justificatifs", required = false)
                                      MultipartFile justificatifs) {
        Map<TypePiece, MultipartFile> pieces = new EnumMap<>(TypePiece.class);
        pieces.put(TypePiece.FACTURE, facture);
        pieces.put(TypePiece.SERVICE_FAIT, serviceFait);
        pieces.put(TypePiece.PV_RECEPTION, pvReception);
        pieces.put(TypePiece.JUSTIFICATIFS, justificatifs);
        return liquiderEngagementUseCase.execute(new LiquiderInput(id, request.propositionId(),
                request.referenceFacture(), request.dateFacture(), request.montantFacture(), request.definitive(),
                ImputationRequest.versImputations(request.imputations()), pieces));
    }

    @Operation(summary = "Établir l'engagement complémentaire d'une facture")
    @PreAuthorize("hasAuthority('ETABLIR_BUDGET_ENGAGEMENT')")
    @PostMapping("/liquidations/{id}/complement")
    public EngagementDetailOutput completer(@PathVariable UUID id,
                                            @Valid @RequestBody(required = false) ComplementRequest request) {
        return completerEngagementUseCase.execute(new ComplementInput(id,
                request == null ? List.of() : ImputationRequest.versImputations(request.imputations())));
    }

    @Operation(summary = "Lister les liquidations")
    @PreAuthorize("hasAuthority('GET_BUDGET_ENGAGEMENT_INFO')")
    @GetMapping("/liquidations")
    public PageRecord<LiquidationOutput> lister(@RequestParam(required = false) EtatLiquidation etat,
                                                @RequestParam(required = false) UUID engagementId,
                                                @Parameter(description = "Seulement celles qui restent à payer")
                                                @RequestParam(defaultValue = "false") boolean aPayer,
                                                @Parameter(description = "Seulement les factures dont l'écart attend")
                                                @RequestParam(defaultValue = "false") boolean enAttente,
                                                @RequestParam(required = false) String texte, Pageable pageable) {
        return listerLiquidationsUseCase.execute(new ListerLiquidationsInput(etat, engagementId, aPayer, enAttente,
                texte, pageable));
    }

    /** Toutes les lignes de la liste filtrée, sans pagination. */
    @Operation(summary = "Exporter les liquidations (XLSX ou PDF)")
    @PreAuthorize("hasAuthority('GET_BUDGET_ENGAGEMENT_INFO')")
    @GetMapping("/liquidations/export")
    public ResponseEntity<byte[]> exporterLiquidations(@RequestParam(required = false) EtatLiquidation etat,
                                                       @RequestParam(required = false) UUID engagementId,
                                                       @RequestParam(defaultValue = "false") boolean aPayer,
                                                       @RequestParam(defaultValue = "false") boolean enAttente,
                                                       @RequestParam(required = false) String texte,
                                                       @RequestParam(required = false) FormatExport format) {
        return exporterLiquidationsUseCase.execute(new ExporterListeInput<>(
                new ListerLiquidationsInput(etat, engagementId, aPayer, enAttente, texte, Pageable.unpaged()), format))
                .enReponse();
    }
}
