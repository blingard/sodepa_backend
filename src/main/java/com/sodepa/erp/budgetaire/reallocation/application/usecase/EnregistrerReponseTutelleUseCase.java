package com.sodepa.erp.budgetaire.reallocation.application.usecase;

import com.sodepa.erp.budgetaire.reallocation.application.inputs.ReponseTutelleInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationDetailOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.ActesReallocationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Enregistre la réponse d'une tutelle (US-BUD-309). */
@Service
@RequiredArgsConstructor
public class EnregistrerReponseTutelleUseCase implements UseCase<ReponseTutelleInput, ReallocationDetailOutput> {

    private final ActesReallocationAdapter adapter;

    @Override
    public ReallocationDetailOutput execute(ReponseTutelleInput input) {
        return adapter.enregistrerReponse(input);
    }
}
