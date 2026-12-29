package com.sodepa.erp.comptabilite.generale.presentation.rest;

import com.sodepa.erp.comptabilite.generale.application.outputs.CompteBancaireOutput;
import com.sodepa.erp.comptabilite.generale.application.usecase.CompteBancaireService;
import com.sodepa.erp.comptabilite.generale.presentation.requests.CompteBancaireRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * API REST de gestion des comptes bancaires SODEPA (M36) :
 * numéros de compte / RIB / IBAN, agences, titulaires, signataires, unités et chéquiers.
 */
@RestController
@RequestMapping("/api/v1/caccounting/bank")
@RequiredArgsConstructor
public class CompteBancaireRestController {

    private final CompteBancaireService compteBancaireService;

    @PreAuthorize("hasAuthority('GET_FULL_BANK_INFO') or hasAuthority('LIST_ALL_BANKS')")
    @GetMapping("{bankId}/comptes")
    public List<CompteBancaireOutput> listerParBanque(@PathVariable UUID bankId) {
        return compteBancaireService.listerParBanque(bankId);
    }

    @PreAuthorize("hasAuthority('GET_FULL_BANK_INFO') or hasAuthority('LIST_ALL_BANKS')")
    @GetMapping("comptes")
    public List<CompteBancaireOutput> listerTous(
            @RequestParam(required = false) String uniteCode,
            @RequestParam(required = false) Boolean actif) {
        return compteBancaireService.listerTous(uniteCode, actif);
    }

    @PreAuthorize("hasAuthority('INIT_CREATE_BANK') or hasAuthority('INIT_UPDATE_BANK_INFO')")
    @PostMapping("{bankId}/comptes")
    @ResponseStatus(HttpStatus.CREATED)
    public CompteBancaireOutput creer(
            @PathVariable UUID bankId,
            @Valid @RequestBody CompteBancaireRequest request) {
        return compteBancaireService.creer(bankId, request);
    }

    @PreAuthorize("hasAuthority('INIT_UPDATE_BANK_INFO')")
    @PutMapping("comptes/{compteId}")
    public CompteBancaireOutput modifier(
            @PathVariable UUID compteId,
            @Valid @RequestBody CompteBancaireRequest request) {
        return compteBancaireService.modifier(compteId, request);
    }

    @PreAuthorize("hasAuthority('INIT_UPDATE_BANK_INFO')")
    @PatchMapping("comptes/{compteId}/statut")
    public CompteBancaireOutput basculerActif(
            @PathVariable UUID compteId,
            @RequestParam boolean actif) {
        return compteBancaireService.basculerActif(compteId, actif);
    }
}
