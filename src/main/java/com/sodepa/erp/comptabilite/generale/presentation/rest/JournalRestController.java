package com.sodepa.erp.comptabilite.generale.presentation.rest;

import com.sodepa.erp.comptabilite.generale.application.inputs.CreateJournalInput;
import com.sodepa.erp.comptabilite.generale.application.inputs.UpdateJournalInput;
import com.sodepa.erp.comptabilite.generale.application.inputs.ValidateOrRejectSubmissionInput;
import com.sodepa.erp.comptabilite.generale.application.outputs.JournalOutput;
import com.sodepa.erp.comptabilite.generale.application.outputs.JournalSmartOutput;
import com.sodepa.erp.comptabilite.generale.application.usecase.*;
import com.sodepa.erp.comptabilite.generale.presentation.requests.CreateJournalRequest;
import com.sodepa.erp.comptabilite.generale.presentation.requests.RejectOrValidateJournalSubmitRequest;
import com.sodepa.erp.comptabilite.generale.presentation.requests.UpdateJournalRequest;
import com.sodepa.erp.utils.PageRecord;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Contrôleur REST exposant les API de gestion des journaux comptables.
 */
@RestController
@RequestMapping("/api/comptabilite/journaux")
@RequiredArgsConstructor
public class JournalRestController {

    private final CreateJournalUseCase createJournalUseCase;
    private final GetActiveJournalByIdUseCase getActiveJournalByIdUseCase;
    private final GetJournalByIdUseCase getJournalByIdUseCase;
    private final GetPageJournauxUseCase getPageJournauxUseCase;
    private final ListJournauxUseCase listJournauxUseCase;
    private final UpdateJournalUseCase updateJournalUseCase;
    private final ToggleActiveJournalUseCase toggleActiveJournalUseCase;
    private final JournalValidateOrRejectUseCase journalValidateOrRejectUseCase;
    private final com.sodepa.erp.comptabilite.generale.infrastructure.adapter.JournalAdapter journalAdapter;

    @PreAuthorize("hasAuthority('INIT_CREATE_JOURNAL')")
    @PostMapping("/init_create")
    public com.sodepa.erp.share.SubmissionOutput initCreate(@Valid @RequestBody CreateJournalRequest request) {
        return createJournalUseCase.execute(enEntree(request));
    }

    /** Contrôle une création sans rien écrire : code journal libre. */
    @PreAuthorize("hasAuthority('INIT_CREATE_JOURNAL')")
    @PostMapping("/verifier-creation")
    public com.sodepa.erp.share.doublons.VerificationCreation verifierCreation(@RequestBody CreateJournalRequest request) {
        return journalAdapter.verifierCreation(enEntree(request));
    }

    private static CreateJournalInput enEntree(CreateJournalRequest request) {
        return CreateJournalInput.builder()
                .code(request.code())
                .intitule(request.intitule())
                .typeJournal(request.typeJournal())
                .build();
    }

    @PreAuthorize("hasAuthority('LIST_ALL_JOURNAUX')")
    @GetMapping("/active_by_id/{id}")
    public JournalSmartOutput getActiveById(@PathVariable UUID id) {
        return getActiveJournalByIdUseCase.execute(id);
    }

    @PreAuthorize("hasAuthority('GET_FULL_JOURNAL_INFO')")
    @GetMapping("/{id}")
    public JournalOutput getById(@PathVariable UUID id) {
        return getJournalByIdUseCase.execute(id);
    }

    @PreAuthorize("hasAuthority('GET_FULL_JOURNAL_INFO')")
    @GetMapping
    public PageRecord<JournalSmartOutput> getByPage(Pageable pageable,
            @org.springframework.web.bind.annotation.RequestParam(required = false) String recherche) {
        return getPageJournauxUseCase.execute(pageable, recherche);
    }

    @PreAuthorize("hasAuthority('LIST_ALL_JOURNAUX')")
    @GetMapping("/list")
    public List<JournalSmartOutput> listAll() {
        return listJournauxUseCase.execute(null);
    }

    @PreAuthorize("hasAuthority('INIT_UPDATE_JOURNAL')")
    @PutMapping("/init_update/{id}")
    public void initUpdate(@PathVariable UUID id, @Valid @RequestBody UpdateJournalRequest request) {
        UpdateJournalInput input = UpdateJournalInput.builder()
                .id(id)
                .code(request.code())
                .intitule(request.intitule())
                .typeJournal(request.typeJournal())
                .actif(request.actif())
                .build();
        updateJournalUseCase.execute(input);
    }

    @PreAuthorize("hasAuthority('INIT_UPDATE_JOURNAL')")
    @PutMapping("/{id}/toggle")
    public void toggleActive(@PathVariable UUID id) {
        toggleActiveJournalUseCase.execute(id);
    }

    @PreAuthorize("hasAuthority('VALIDATE_OR_REJECT_JOURNAL')")
    @PutMapping("/validate_or_reject/{id}")
    public void validateOrReject(@PathVariable UUID id, @Valid @RequestBody RejectOrValidateJournalSubmitRequest request) {
        ValidateOrRejectSubmissionInput input = new ValidateOrRejectSubmissionInput(
                id,
                request.decision(),
                request.notes(),
                request.checkerOperationType()
        );
        journalValidateOrRejectUseCase.execute(input);
    }
}
