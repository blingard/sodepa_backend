package com.sodepa.erp.comptabilite.generale.presentation.rest;

import com.sodepa.erp.comptabilite.generale.application.inputs.CreateTiersInput;
import com.sodepa.erp.comptabilite.generale.application.inputs.UpdateTiersInput;
import com.sodepa.erp.comptabilite.generale.application.inputs.ValidateOrRejectSubmissionInput;
import com.sodepa.erp.comptabilite.generale.application.outputs.TiersOutput;
import com.sodepa.erp.comptabilite.generale.application.outputs.TiersSmartOutput;
import com.sodepa.erp.comptabilite.generale.application.usecase.*;
import com.sodepa.erp.comptabilite.generale.presentation.requests.CreateTiersRequest;
import com.sodepa.erp.comptabilite.generale.presentation.requests.UpdateTiersRequest;
import com.sodepa.erp.comptabilite.generale.presentation.requests.RejectOrValidateTiersSubmitRequest;
import com.sodepa.erp.utils.PageRecord;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.*;

import java.util.Set;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Contrôleur REST exposant les points de terminaison pour `TiersRestController`.
 * Permet la gestion sécurisée des opérations de l'ERP SODEPA.
 */
@RestController
@RequestMapping("/api/v1/caccounting/tiers")
@RequiredArgsConstructor
public class TiersRestController {

    private final CreateTiersUseCase createTiersUseCase;
    private final GetActiveTiersByIdUseCase getActiveTiersByIdUseCase;
    private final GetTiersByIdUseCase getTiersByIdUseCase;
    private final GetPageTiersUseCase getPageTiersUseCase;
    private final ListTiersUseCase listTiersUseCase;
    private final UpdateTiersUseCase updateTiersUseCase;
    private final TiersValidateOrRejectUseCase tiersValidateOrRejectUseCase;
    private final com.sodepa.erp.comptabilite.generale.infrastructure.adapter.TiersAdapter tiersAdapter;

    @PreAuthorize("hasAuthority('INIT_CREATE_TIERS')")
    @PostMapping("/init_create")
    public com.sodepa.erp.share.SubmissionOutput createTiers(@Valid @RequestBody CreateTiersRequest request) {
        return createTiersUseCase.execute(enEntree(request));
    }

    /** Contrôle une création sans rien écrire : refus et doublons probables, champ par champ. */
    @PreAuthorize("hasAuthority('INIT_CREATE_TIERS')")
    @PostMapping("/verifier-creation")
    public com.sodepa.erp.share.doublons.VerificationCreation verifierCreation(@RequestBody CreateTiersRequest request) {
        return tiersAdapter.verifierCreation(enEntree(request));
    }

    private static CreateTiersInput enEntree(CreateTiersRequest request) {
        return new CreateTiersInput(request.raisonSociale(), request.adresse(), request.telephone(), request.email(),
                request.typeTiers(), request.compteCollectifCode(), request.motifDoublon());
    }

    @PreAuthorize("hasAuthority('LIST_ALL_TIERS')")
    @GetMapping("/active_by_id/{id}")
    public TiersSmartOutput getActiveTiersById(@PathVariable UUID id) {
        return getActiveTiersByIdUseCase.execute(id);
    }

    @PreAuthorize("hasAuthority('GET_FULL_TIERS_INFO')")
    @GetMapping("/{id}")
    public TiersOutput getTiersById(@PathVariable UUID id) {
        return getTiersByIdUseCase.execute(id);
    }

    @PreAuthorize("hasAuthority('GET_FULL_TIERS_INFO')")
    @GetMapping
    public PageRecord<TiersSmartOutput> getTiersByPage(Pageable pageable,
            @org.springframework.web.bind.annotation.RequestParam(required = false) String recherche) {
        return getPageTiersUseCase.execute(pageable, recherche);
    }

    @PreAuthorize("hasAuthority('LIST_ALL_TIERS')")
    @GetMapping("/list")
    public Set<TiersSmartOutput> listAllActiveTiers() {
        return listTiersUseCase.execute(null);
    }

    @PreAuthorize("hasAuthority('INIT_UPDATE_TIERS')")
    @PutMapping("/init_update/{id}")
    public void updateTiers(@PathVariable UUID id, @Valid @RequestBody UpdateTiersRequest request) {
        UpdateTiersInput input = new UpdateTiersInput(
                id,
                request.code(),
                request.raisonSociale(),
                request.adresse(),
                request.telephone(),
                request.email(),
                request.typeTiers(),
                request.compteCollectifCode(),
                request.actif()
        );
        updateTiersUseCase.execute(input);
    }

    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_TIERS')")
    @PutMapping("/validate_or_reject/{id}")
    public void validateOrReject(@PathVariable UUID id, @Valid @RequestBody RejectOrValidateTiersSubmitRequest request) {
        ValidateOrRejectSubmissionInput input = new ValidateOrRejectSubmissionInput(
                id,
                request.decision(),
                request.notes(),
                request.checkerOperationType()
        );
        tiersValidateOrRejectUseCase.execute(input);
    }
}
