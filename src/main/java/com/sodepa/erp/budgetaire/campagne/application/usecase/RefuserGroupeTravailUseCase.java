package com.sodepa.erp.budgetaire.campagne.application.usecase;

import com.sodepa.erp.budgetaire.campagne.application.inputs.MotifCampagneInput;
import com.sodepa.erp.budgetaire.campagne.application.outputs.GroupeTravailOutput;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.GroupeTravailAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Rend la décision du groupe à la DPD (US-BUD-503). */
@Service
@RequiredArgsConstructor
public class RefuserGroupeTravailUseCase implements UseCase<MotifCampagneInput, GroupeTravailOutput> {

    private final GroupeTravailAdapter adapter;

    @Override
    public GroupeTravailOutput execute(MotifCampagneInput input) {
        return adapter.refuserGroupe(input);
    }
}
