package com.sodepa.erp.budgetaire.caisse.presentation.rest;

import com.sodepa.erp.budgetaire.caisse.application.inputs.JustifierInput;
import com.sodepa.erp.budgetaire.caisse.application.inputs.ReapprovisionnerInput;
import com.sodepa.erp.budgetaire.caisse.application.outputs.CaisseOutput;
import com.sodepa.erp.budgetaire.caisse.application.usecase.JustifierCaisseUseCase;
import com.sodepa.erp.budgetaire.caisse.application.usecase.ListerCaissesUseCase;
import com.sodepa.erp.budgetaire.caisse.application.usecase.ReapprovisionnerCaisseUseCase;
import com.sodepa.erp.budgetaire.caisse.presentation.requests.JustifierRequest;
import com.sodepa.erp.budgetaire.caisse.presentation.requests.ReapprovisionnerRequest;
import com.sodepa.erp.budgetaire.depense.presentation.requests.ImputationRequest;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.liquidation.application.outputs.LiquidationOutput;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/** Caisse B : réapprovisionnement et justification (US-BUD-222). */
@RestController
@RequestMapping("/api/budget/caisse-b")
@RequiredArgsConstructor
@Tag(name = "Budget — caisse B", description = "Réapprovisionnement de la caisse B et imputation de ses dépenses")
public class CaisseBRestController {

    private final ReapprovisionnerCaisseUseCase reapprovisionnerCaisseUseCase;
    private final JustifierCaisseUseCase justifierCaisseUseCase;
    private final ListerCaissesUseCase listerCaissesUseCase;

    @Operation(summary = "Consulter la caisse B de chaque structure")
    @PreAuthorize("hasAuthority('GET_BUDGET_ENGAGEMENT_INFO')")
    @GetMapping
    public List<CaisseOutput> lister() {
        return listerCaissesUseCase.execute(null);
    }

    /** Formulaire multipart : la partie {@code reapprovisionnement} (JSON) et la demande, {@code document}. */
    @Operation(summary = "Engager un réapprovisionnement")
    @PreAuthorize("hasAuthority('GERER_BUDGET_CAISSE_B')")
    @PostMapping(value = "/reapprovisionnements", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public EngagementDetailOutput reapprovisionner(
            @Valid @RequestPart("reapprovisionnement") ReapprovisionnerRequest request,
            @RequestPart("document") MultipartFile document) {
        return reapprovisionnerCaisseUseCase.execute(new ReapprovisionnerInput(request.reference(),
                request.beneficiaire(), ImputationRequest.versImputations(request.imputations()), document));
    }

    /** Formulaire multipart : la partie {@code justification} (JSON) et les pièces, {@code document}. */
    @Operation(summary = "Justifier un réapprovisionnement")
    @PreAuthorize("hasAuthority('GERER_BUDGET_CAISSE_B')")
    @PostMapping(value = "/reapprovisionnements/{id}/justifications", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public LiquidationOutput justifier(@PathVariable UUID id,
                                       @Valid @RequestPart("justification") JustifierRequest request,
                                       @RequestPart("document") MultipartFile document) {
        return justifierCaisseUseCase.execute(new JustifierInput(id, request.reference(),
                ImputationRequest.versImputations(request.depenses()), document));
    }
}
