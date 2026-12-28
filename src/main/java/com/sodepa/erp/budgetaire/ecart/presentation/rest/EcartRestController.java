package com.sodepa.erp.budgetaire.ecart.presentation.rest;

import com.sodepa.erp.budgetaire.ecart.application.inputs.ExpliquerEcartInput;
import com.sodepa.erp.budgetaire.ecart.application.inputs.ListerEcartsInput;
import com.sodepa.erp.budgetaire.ecart.application.outputs.EcartOutput;
import com.sodepa.erp.budgetaire.ecart.application.outputs.EcartsDuMoisOutput;
import com.sodepa.erp.budgetaire.ecart.application.usecase.ExpliquerEcartUseCase;
import com.sodepa.erp.budgetaire.ecart.application.usecase.ListerEcartsUseCase;
import com.sodepa.erp.budgetaire.ecart.application.usecase.TelechargerPieceEcartUseCase;
import com.sodepa.erp.budgetaire.ecart.presentation.requests.ExpliquerEcartRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Dépassements et économies à expliquer (US-BUD-403). */
@RestController
@RequestMapping("/api/budget/ecarts")
@RequiredArgsConstructor
@Tag(name = "Budget — écarts", description = "Dépassements et économies du mois, avec leurs causes")
public class EcartRestController {

    private final ListerEcartsUseCase listerEcartsUseCase;
    private final ExpliquerEcartUseCase expliquerEcartUseCase;
    private final TelechargerPieceEcartUseCase telechargerPieceEcartUseCase;

    @Operation(summary = "Lister les écarts d'un mois")
    @PreAuthorize("hasAuthority('GET_BUDGET_RAPPORT_INFO')")
    @GetMapping
    public EcartsDuMoisOutput listerEcarts(@RequestParam Integer annee, @RequestParam Integer mois,
                                           @RequestParam(required = false) UUID structureId) {
        return listerEcartsUseCase.execute(new ListerEcartsInput(annee, mois, structureId));
    }

    /** Refusé en 409 une fois le rapport du mois remis, ou si la ligne n'a pas d'écart. */
    @Operation(summary = "Expliquer un écart et joindre ses justificatifs")
    @PreAuthorize("hasAuthority('EXPLIQUER_BUDGET_ECART')")
    @PostMapping(value = "/expliquer", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public EcartOutput expliquer(@Valid @ModelAttribute ExpliquerEcartRequest request) {
        return expliquerEcartUseCase.execute(new ExpliquerEcartInput(request.annee(), request.mois(),
                request.ligneId(), request.cause(), request.pieces()));
    }

    @Operation(summary = "Télécharger le justificatif d'un écart")
    @PreAuthorize("hasAuthority('GET_BUDGET_RAPPORT_INFO')")
    @GetMapping("/pieces/{pieceId}")
    public ResponseEntity<byte[]> piece(@PathVariable UUID pieceId) {
        return telechargerPieceEcartUseCase.execute(pieceId).enReponse();
    }
}
