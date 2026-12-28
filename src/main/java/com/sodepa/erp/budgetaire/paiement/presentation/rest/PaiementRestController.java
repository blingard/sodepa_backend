package com.sodepa.erp.budgetaire.paiement.presentation.rest;

import com.sodepa.erp.budgetaire.paiement.application.inputs.ConstaterPaiementInput;
import com.sodepa.erp.budgetaire.paiement.application.outputs.PaiementOutput;
import com.sodepa.erp.budgetaire.paiement.application.usecase.ConstaterPaiementUseCase;
import com.sodepa.erp.budgetaire.paiement.application.usecase.ListerPaiementsUseCase;
import com.sodepa.erp.budgetaire.paiement.presentation.requests.ConstaterPaiementRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Paiements constatés par la Trésorerie (US-BUD-216). */
@RestController
@RequestMapping("/api/budget")
@RequiredArgsConstructor
@Tag(name = "Budget — paiements", description = "Paiements faits par la Trésorerie sur les bons liquidés")
public class PaiementRestController {

    private final ConstaterPaiementUseCase constaterPaiementUseCase;
    private final ListerPaiementsUseCase listerPaiementsUseCase;

    /**
     * Le même paiement renvoyé rend le même résultat, sans effet. Au-delà du
     * liquidé, 409 {@code PAIEMENT_EXCESSIF} : le chef du budget est prévenu.
     */
    @Operation(summary = "Constater un paiement")
    @PreAuthorize("hasAuthority('CONSTATER_BUDGET_PAIEMENT')")
    @PostMapping("/paiements")
    public PaiementOutput constater(@Valid @RequestBody ConstaterPaiementRequest request) {
        return constaterPaiementUseCase.execute(new ConstaterPaiementInput(request.cle(), request.engagement(),
                request.montant(), request.datePaiement(), request.mode(), request.reference())).exigerConstate();
    }

    @Operation(summary = "Lister les paiements d'un bon d'engagement")
    @PreAuthorize("hasAuthority('GET_BUDGET_ENGAGEMENT_INFO')")
    @GetMapping("/engagements/{id}/paiements")
    public List<PaiementOutput> lister(@PathVariable UUID id) {
        return listerPaiementsUseCase.execute(id);
    }
}
