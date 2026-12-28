package com.sodepa.erp.budgetaire.reallocation.application.usecase;

import com.sodepa.erp.budgetaire.reallocation.application.inputs.ActeReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationDetailOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.ActesReallocationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Enregistre la saisine d'une tutelle (US-BUD-309). */
@Service
@RequiredArgsConstructor
public class SaisirTutelleUseCase implements UseCase<ActeReallocationInput, ReallocationDetailOutput> {

    private final ActesReallocationAdapter adapter;

    @Override
    public ReallocationDetailOutput execute(ActeReallocationInput input) {
        return adapter.saisirTutelle(input);
    }
}
