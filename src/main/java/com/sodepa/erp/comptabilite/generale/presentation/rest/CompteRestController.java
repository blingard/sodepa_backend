package com.sodepa.erp.comptabilite.generale.presentation.rest;

import com.sodepa.erp.comptabilite.generale.application.inputs.CreateCompteInput;
import com.sodepa.erp.comptabilite.generale.application.inputs.UpdateCompteInput;
import com.sodepa.erp.comptabilite.generale.application.inputs.ValidateOrRejectSubmissionInput;
import com.sodepa.erp.comptabilite.generale.application.outputs.CompteOutput;
import com.sodepa.erp.comptabilite.generale.application.outputs.CompteSmartOutput;
import com.sodepa.erp.comptabilite.generale.application.usecase.*;
import com.sodepa.erp.comptabilite.generale.presentation.requests.CreateCompteRequest;
import com.sodepa.erp.comptabilite.generale.presentation.requests.RejectOrValidateCompteSubmitRequest;
import com.sodepa.erp.comptabilite.generale.presentation.requests.UpdateCompteRequest;
import com.sodepa.erp.utils.PageRecord;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Contrôleur REST exposant les API de gestion des comptes.
 */
@RestController
@RequestMapping("/api/v1/caccounting/compte")
@RequiredArgsConstructor
public class CompteRestController {
    private final CreateCompteUseCase createCompteUseCase;
    private final GetActiveCompteByIdUseCase getActiveCompteByIdUseCase;
    private final GetCompteByIdUseCase getCompteByIdUseCase;
    private final GetPageComptesUseCase getPageComptesUseCase;
    private final ListComptesUseCase listComptesUseCase;
    private final UpdateCompteUseCase updateCompteUseCase;
    private final DeleteCompteUseCase deleteCompteUseCase;
    private final CompteValidateOrRejectUseCase compteValidateOrRejectUseCase;
    private final com.sodepa.erp.comptabilite.generale.infrastructure.adapter.CompteAdapter compteAdapter;

    @PreAuthorize("hasAuthority('INIT_CREATE_COMPTE')")
    @PostMapping("/init_create")
    public void createCompte(@Valid @RequestBody CreateCompteRequest request) {
        createCompteUseCase.execute(enEntree(request));
    }

    /** Contrôle une création sans rien écrire : numéro libre, compte parent existant. */
    @PreAuthorize("hasAuthority('INIT_CREATE_COMPTE')")
    @PostMapping("/verifier-creation")
    public com.sodepa.erp.share.doublons.VerificationCreation verifierCreation(@RequestBody CreateCompteRequest request) {
        return compteAdapter.verifierCreation(enEntree(request));
    }

    private static CreateCompteInput enEntree(CreateCompteRequest request) {
        return CreateCompteInput.builder()
                .code(request.code())
                .intitule(request.intitule())
                .parentCode(request.parentCode())
                .niveau(request.niveau())
                .typeAnalytique(request.typeAnalytique())
                .nature(request.nature())
                .isAuxiliaire(request.isAuxiliaire())
                .build();
    }

    @PreAuthorize("hasAuthority('LIST_ALL_COMPTE')")
    @GetMapping("/active_by_id/{id}")
    public CompteSmartOutput getActiveCompteSmart(@Valid @PathVariable UUID id) {
        return getActiveCompteByIdUseCase.execute(id);
    }

    @PreAuthorize("hasAuthority('GET_FULL_COMPTE_INFO')")
    @GetMapping("/{id}")
    public CompteOutput getCompte(@Valid @PathVariable UUID id) {
        return getCompteByIdUseCase.execute(id);
    }

    @PreAuthorize("hasAuthority('GET_FULL_COMPTE_INFO')")
    @GetMapping
    public PageRecord<CompteSmartOutput> getComptePage(@Valid @PageableDefault Pageable pageable,
            @org.springframework.web.bind.annotation.RequestParam(required = false) String recherche) {
        return getPageComptesUseCase.execute(pageable, recherche);
    }

    @PreAuthorize("hasAuthority('LIST_ALL_COMPTE')")
    @GetMapping("/list")
    public List<CompteSmartOutput> getCompteList() {
        return listComptesUseCase.execute(null);
    }

    @PreAuthorize("hasAuthority('INIT_UPDATE_COMPTE')")
    @PutMapping("/init_update/{id}")
    public void updateCompte(@Valid @RequestBody UpdateCompteRequest request, @Valid @PathVariable UUID id) {
        UpdateCompteInput input = UpdateCompteInput.builder()
                .id(id)
                .code(request.code())
                .intitule(request.intitule())
                .parentCode(request.parentCode())
                .niveau(request.niveau())
                .typeAnalytique(request.typeAnalytique())
                .nature(request.nature())
                .isAuxiliaire(request.isAuxiliaire())
                .build();
        updateCompteUseCase.execute(input);
    }

    @PreAuthorize("hasAuthority('INIT_UPDATE_COMPTE')")
    @DeleteMapping("/{id}")
    public void deleteCompte(@Valid @PathVariable UUID id) {
        deleteCompteUseCase.execute(id);
    }

    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_COMPTE')")
    @PutMapping("/validate_or_reject/{id}")
    public void validateOrRejectUpdate(@NotNull @PathVariable UUID id, @Valid @RequestBody RejectOrValidateCompteSubmitRequest request) {
        ValidateOrRejectSubmissionInput input = new ValidateOrRejectSubmissionInput(
                id,
                request.decision(),
                request.notes(),
                request.checkerOperationType()
        );
        compteValidateOrRejectUseCase.execute(input);
    }
}
