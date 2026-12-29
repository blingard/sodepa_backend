package com.sodepa.erp.tresorerie.caisses.presentation.rest;

import com.sodepa.erp.tresorerie.caisses.application.outputs.CaisseOutput;
import com.sodepa.erp.tresorerie.caisses.application.usecase.CaisseService;
import com.sodepa.erp.tresorerie.caisses.infrastructure.entities.TypeCaisse;
import com.sodepa.erp.tresorerie.caisses.presentation.requests.CaisseRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * API REST du référentiel des caisses centrales et d'unités SODEPA (M37) :
 * Types A (recettes) et B (menues dépenses), fonds de caisse, plafonds et caissiers.
 */
@RestController
@RequestMapping({"/api/tresorerie/caisses", "/api/v1/tresorerie/caisses"})
@RequiredArgsConstructor
@Tag(name = "Trésorerie — Caisses (Types A & B)", description = "Référentiel des caisses centrales et d'unités, fonds, plafonds et caissiers")
public class CaisseRestController {

    private final CaisseService caisseService;

    @GetMapping
    @PreAuthorize("hasAuthority('VIEW_REGIE')")
    @Operation(summary = "Lister les fiches de caisse (filtrables par unité, type A/B/Centrale et statut)")
    public List<CaisseOutput> lister(
            @RequestParam(required = false) String uniteCode,
            @RequestParam(required = false) TypeCaisse typeCaisse,
            @RequestParam(required = false) Boolean actif) {
        return caisseService.lister(uniteCode, typeCaisse, actif);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('VIEW_REGIE')")
    @Operation(summary = "Consulter une fiche de caisse par identifiant")
    public CaisseOutput obtenir(@PathVariable UUID id) {
        return caisseService.obtenir(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CREATE_APPROVISIONNEMENT') or hasAuthority('INIT_CREATE_BANK')")
    @Operation(summary = "Créer une fiche de caisse centrale ou d'unité")
    public CaisseOutput creer(@Valid @RequestBody CaisseRequest request) {
        return caisseService.creer(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('CREATE_APPROVISIONNEMENT') or hasAuthority('INIT_UPDATE_BANK_INFO')")
    @Operation(summary = "Modifier une fiche de caisse (plafond, fonds, caissiers, compte OHADA)")
    public CaisseOutput modifier(@PathVariable UUID id, @Valid @RequestBody CaisseRequest request) {
        return caisseService.modifier(id, request);
    }

    @PatchMapping("/{id}/statut")
    @PreAuthorize("hasAuthority('CREATE_APPROVISIONNEMENT') or hasAuthority('INIT_UPDATE_BANK_INFO')")
    @Operation(summary = "Activer ou désactiver une fiche de caisse")
    public CaisseOutput basculerActif(@PathVariable UUID id, @RequestParam boolean actif) {
        return caisseService.basculerActif(id, actif);
    }
}
