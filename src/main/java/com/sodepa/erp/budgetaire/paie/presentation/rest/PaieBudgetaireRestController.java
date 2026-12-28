package com.sodepa.erp.budgetaire.paie.presentation.rest;

import com.sodepa.erp.budgetaire.depense.presentation.requests.ImputationRequest;
import com.sodepa.erp.budgetaire.paie.application.inputs.EngagerPaieInput;
import com.sodepa.erp.budgetaire.paie.application.inputs.MoisPaieInput;
import com.sodepa.erp.budgetaire.paie.application.outputs.PaieMoisOutput;
import com.sodepa.erp.budgetaire.paie.application.outputs.ResultatPaieOutput;
import com.sodepa.erp.budgetaire.paie.application.usecase.EngagerPaieUseCase;
import com.sodepa.erp.budgetaire.paie.application.usecase.ListerPaieUseCase;
import com.sodepa.erp.budgetaire.paie.application.usecase.SignerPaieUseCase;
import com.sodepa.erp.budgetaire.paie.presentation.requests.EngagerPaieRequest;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** Engagement de la paie du mois (US-BUD-221). */
@RestController
@RequestMapping("/api/budget/paie")
@RequiredArgsConstructor
@Tag(name = "Budget — paie", description = "Engagement mensuel de la masse salariale")
public class PaieBudgetaireRestController {

    private final EngagerPaieUseCase engagerPaieUseCase;
    private final SignerPaieUseCase signerPaieUseCase;
    private final ListerPaieUseCase listerPaieUseCase;

    /**
     * Formulaire multipart : la partie {@code paie} (JSON) et les états signés,
     * {@code document}. Sans effet, et {@code dejaEngagee}, si le mois l'est déjà.
     */
    @Operation(summary = "Engager la paie d'un mois")
    @PreAuthorize("hasAuthority('ENGAGER_BUDGET_PAIE')")
    @PostMapping(value = "/{annee}/{mois}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResultatPaieOutput engager(@PathVariable int annee, @PathVariable int mois,
                                      @Valid @RequestPart("paie") EngagerPaieRequest request,
                                      @RequestPart("document") MultipartFile document) {
        return engagerPaieUseCase.execute(new EngagerPaieInput(annee, mois, request.reference(),
                ImputationRequest.versImputations(request.lignes()), document));
    }

    @Operation(summary = "Signer tous les bons de la paie d'un mois")
    @PreAuthorize("hasAuthority('TRAITER_BUDGET_ENGAGEMENT')")
    @PostMapping("/{annee}/{mois}/signer")
    public PaieMoisOutput signer(@PathVariable int annee, @PathVariable int mois) {
        return signerPaieUseCase.execute(new MoisPaieInput(annee, mois));
    }

    @Operation(summary = "Lister les paies engagées d'un exercice")
    @PreAuthorize("hasAuthority('GET_BUDGET_ENGAGEMENT_INFO')")
    @GetMapping
    public List<PaieMoisOutput> lister(@RequestParam int annee) {
        return listerPaieUseCase.execute(annee);
    }
}
