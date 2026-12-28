package com.sodepa.erp.budgetaire.campagne.application.usecase;

import com.sodepa.erp.budgetaire.campagne.application.inputs.PreparerGroupeInput;
import com.sodepa.erp.budgetaire.campagne.application.outputs.GroupeTravailOutput;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.GroupeTravailAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Compose le groupe de travail (US-BUD-503). */
@Service
@RequiredArgsConstructor
public class PreparerGroupeTravailUseCase implements UseCase<PreparerGroupeInput, GroupeTravailOutput> {

    private final GroupeTravailAdapter adapter;

    @Override
    public GroupeTravailOutput execute(PreparerGroupeInput input) {
        return adapter.preparerGroupe(input);
    }
}
