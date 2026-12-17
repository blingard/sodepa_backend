package com.sodepa.erp.comptabilite.generale.presentation.rest;

import com.sodepa.erp.comptabilite.generale.application.inputs.LigneInput;
import com.sodepa.erp.comptabilite.generale.application.inputs.SaisieEcritureInput;
import com.sodepa.erp.comptabilite.generale.application.inputs.SimulationTvaInput;
import com.sodepa.erp.comptabilite.generale.application.outputs.EcritureOutput;
import com.sodepa.erp.comptabilite.generale.application.outputs.SimulationTvaResponse;
import com.sodepa.erp.comptabilite.generale.application.usecase.*;
import com.sodepa.erp.comptabilite.generale.presentation.requests.SaisieEcritureRequest;
import com.sodepa.erp.comptabilite.generale.presentation.requests.SimulationTvaRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Contrôleur REST exposant les API de gestion des écritures comptables.
 */
@RestController
@RequestMapping("/api/comptabilite/ecritures")
@RequiredArgsConstructor
public class EcritureRestController {

    private final SaisirEcritureUseCase saisirEcritureUseCase;
    private final SimulerTvaUseCase simulerTvaUseCase;
    private final SoumettreEcritureUseCase soumettreEcritureUseCase;
    private final ValiderEcritureUseCase validerEcritureUseCase;
    private final RejeterEcritureUseCase rejeterEcritureUseCase;
    private final GetEcritureByIdUseCase getEcritureByIdUseCase;
    private final com.sodepa.erp.comptabilite.generale.infrastructure.adapter.EcritureAdapter ecritureAdapter;

    /**
     * Liste les écritures comptables (y compris celles en cours de validation dans ClickHouse avec `enCoursDeModification = true`).
     */
    @PreAuthorize("hasAuthority('VIEW_ECRITURE')")
    @GetMapping
    public java.util.List<EcritureOutput> listerEcritures() {
        return ecritureAdapter.listerEcritures();
    }

    /**
     * Saisit une nouvelle écriture comptable.
     *
     * @param request la requête de saisie
     * @return l'écriture créée
     */
    @PreAuthorize("hasAuthority('INIT_CREATE_ECRITURE')")
    @PostMapping
    public EcritureOutput saisirEcriture(@Valid @RequestBody SaisieEcritureRequest request) {
        return saisirEcritureUseCase.execute(enEntree(request));
    }

    /** Contrôle une saisie sans rien écrire : refus et doublons probables. */
    @PreAuthorize("hasAuthority('INIT_CREATE_ECRITURE')")
    @PostMapping("/verifier-creation")
    public com.sodepa.erp.share.doublons.VerificationCreation verifierCreation(@RequestBody SaisieEcritureRequest request) {
        return ecritureAdapter.verifierCreation(enEntree(request));
    }

    private static SaisieEcritureInput enEntree(SaisieEcritureRequest request) {
        return new SaisieEcritureInput(
                request.journalId(),
                null,
                request.libelle(),
                request.dateComptable(),
                request.typeDevise(),
                request.tauxChange(),
                request.lignes().stream().map(l -> new LigneInput(
                        l.compteCode(),
                        l.tiersId(),
                        l.debit(),
                        l.credit(),
                        l.libelleLigne()
                )).collect(Collectors.toList()),
                request.motifDoublon()
        );
    }

    /**
     * Simule les lignes d'écriture comptable pour une opération soumise à la TVA.
     *
     * @param request la requête de simulation
     * @return la réponse de simulation
     */
    @PreAuthorize("hasAuthority('INIT_CREATE_ECRITURE')")
    @PostMapping("/simuler-tva")
    public SimulationTvaResponse simulerTva(@Valid @RequestBody SimulationTvaRequest request) {
        SimulationTvaInput input = new SimulationTvaInput(
                request.montantHt(),
                request.tauxTva(),
                request.compteHtCode()
        );
        return simulerTvaUseCase.execute(input);
    }

    /**
     * Soumet une écriture brouillon pour validation.
     *
     * @param id l'identifiant de l'écriture
     * @return l'écriture soumise
     */
    @PreAuthorize("hasAuthority('INIT_CREATE_ECRITURE')")
    @PostMapping("/{id}/soumettre")
    public EcritureOutput soumettrePourValidation(@PathVariable UUID id) {
        return soumettreEcritureUseCase.execute(id);
    }

    /**
     * Valide définitivement une écriture soumise.
     *
     * @param id l'identifiant de l'écriture
     * @return l'écriture validée
     */
    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_ECRITURE')")
    @PostMapping("/{id}/valider")
    public EcritureOutput validerEcriture(@PathVariable UUID id) {
        return validerEcritureUseCase.execute(id);
    }

    /**
     * Rejette une écriture soumise.
     *
     * @param id l'identifiant de l'écriture
     * @return l'écriture rejetée
     */
    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_ECRITURE')")
    @PostMapping("/{id}/rejeter")
    public EcritureOutput rejeterEcriture(@PathVariable UUID id) {
        return rejeterEcritureUseCase.execute(id);
    }

    /**
     * Récupère une écriture par son identifiant.
     *
     * @param id l'identifiant de l'écriture
     * @return l'écriture
     */
    @PreAuthorize("hasAuthority('VIEW_ECRITURE')")
    @GetMapping("/{id}")
    public EcritureOutput getEcritureById(@PathVariable UUID id) {
        return getEcritureByIdUseCase.execute(id);
    }
}
