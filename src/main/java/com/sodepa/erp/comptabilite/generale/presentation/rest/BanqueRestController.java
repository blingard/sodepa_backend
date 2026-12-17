package com.sodepa.erp.comptabilite.generale.presentation.rest;

import com.sodepa.erp.comptabilite.generale.application.inputs.UpdateBankImageInput;
import com.sodepa.erp.comptabilite.generale.application.inputs.UpdateBankInput;
import com.sodepa.erp.comptabilite.generale.application.inputs.ValidateOrRejectSubmissionInput;
import com.sodepa.erp.comptabilite.generale.application.outputs.BankOutput;
import com.sodepa.erp.comptabilite.generale.application.outputs.BankSmartOutput;
import com.sodepa.erp.comptabilite.generale.application.usecase.*;
import com.sodepa.erp.comptabilite.generale.presentation.requests.CreateBankRequest;
import com.sodepa.erp.comptabilite.generale.application.inputs.CreateBankInput;
import com.sodepa.erp.comptabilite.generale.presentation.requests.RejectOrValidateBankSubmitRequest;
import com.sodepa.erp.comptabilite.generale.presentation.requests.UpdateBankRequest;
import com.sodepa.erp.utils.PageRecord;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;


import java.util.Set;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Contrôleur REST exposant les API de gestion des banques partenaires.
 */
@RestController
@RequestMapping("/api/v1/caccounting/bank")
@RequiredArgsConstructor
public class BanqueRestController {
    private final CreateBankUseCase createBankUseCase;
    private final GetActiveBankByIdUseCase getActiveBankByIdUseCase;
    private final GetBankByIdUseCase getBankByIdUseCase;
    private final GetPageBankInfosUseCase getPageBankInfosUseCase;
    private final ListBankSmartInfosUseCase listBankSmartInfosUseCase;
    private final UpdateBankImageUseCase updateBankImageUseCase;
    private final UpdateBankUseCase updateBankUseCase;
    private final BankValidateOrRejectUseCase bankValidateOrRejectUseCase;
    private final com.sodepa.erp.comptabilite.generale.infrastructure.adapter.BankAdapter bankAdapter;


    @PreAuthorize("hasAuthority('INIT_CREATE_BANK')")
    @PostMapping(value = "init_create", consumes = org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE)
    public com.sodepa.erp.share.SubmissionOutput createBank(
            @Valid @RequestPart("request") CreateBankRequest request,
            @RequestPart(name = "file", required = false) MultipartFile logo) {
        CreateBankInput input = new CreateBankInput(request.name(), request.accountAccountingCode(), logo, request.motifDoublon());
        return createBankUseCase.execute(input);
    }

    @PreAuthorize("hasAuthority('INIT_CREATE_BANK')")
    @PostMapping(value = "init_create", consumes = org.springframework.http.MediaType.APPLICATION_JSON_VALUE)
    public com.sodepa.erp.share.SubmissionOutput createBankJson(@Valid @RequestBody CreateBankRequest request) {
        CreateBankInput input = new CreateBankInput(request.name(), request.accountAccountingCode(), null,
                request.motifDoublon());
        return createBankUseCase.execute(input);
    }

    /** Contrôle une création sans rien écrire : refus et doublons probables, champ par champ. */
    @PreAuthorize("hasAuthority('INIT_CREATE_BANK')")
    @PostMapping("verifier-creation")
    public com.sodepa.erp.share.doublons.VerificationCreation verifierCreation(
            @RequestBody CreateBankRequest request) {
        return bankAdapter.verifierCreation(new CreateBankInput(request.name(), request.accountAccountingCode(),
                null, null));
    }

    @PreAuthorize("hasAuthority('LIST_ALL_BANKS')")
    @GetMapping("active_by_id/{id}")
    public BankSmartOutput getActiveBankSmart(@Valid @PathVariable UUID id) {
        return getActiveBankByIdUseCase.execute(id);
    }

    @PreAuthorize("hasAuthority('GET_FULL_BANK_INFO')")
    @GetMapping("{id}")
    public BankOutput getBankSmart(@Valid @PathVariable UUID id) {
        return getBankByIdUseCase.execute(id);
    }

    @PreAuthorize("hasAuthority('GET_FULL_BANK_INFO')")
    @GetMapping
    public PageRecord<BankSmartOutput> getBankPage(@Valid @PageableDefault Pageable pageable,
            @org.springframework.web.bind.annotation.RequestParam(required = false) String recherche) {
        return getPageBankInfosUseCase.execute(pageable, recherche);
    }

    @PreAuthorize("hasAuthority('LIST_ALL_BANKS')")
    @GetMapping("list")
    public Set<BankSmartOutput> getBankPage() {
        return listBankSmartInfosUseCase.execute(null);
    }

    @PreAuthorize("hasAuthority('INIT_UPDATE_BANK_INFO')")
    @PutMapping("init_update/{id}")
    public void update(@Valid @RequestBody UpdateBankRequest request, @Valid @PathVariable UUID id) {
        UpdateBankInput input = new UpdateBankInput(id, request.code(), request.name(), request.accountingCode(),
                request.logo(), request.status());
        updateBankUseCase.execute(input);
    }

    @PreAuthorize("hasAuthority('INIT_UPDATE_BANK_INFO')")
    @PutMapping("init_update_image/{id}")
    public void updateLogo(@NotNull @RequestPart(name = "file") MultipartFile logo, @Valid @PathVariable UUID id) {
        UpdateBankImageInput input = new UpdateBankImageInput(id, logo);
        updateBankImageUseCase.execute(input);
    }

    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_BANK_INFO')")
    @PutMapping("validate_or_reject/{id}")
    public void validateOrRejectUpdate(@NotNull @PathVariable UUID id, @Valid @RequestBody RejectOrValidateBankSubmitRequest request) {
        ValidateOrRejectSubmissionInput input = new ValidateOrRejectSubmissionInput(id,
                request.decision(), request.notes(), request.checkerOperationType());
        bankValidateOrRejectUseCase.execute(input);
    }
}
