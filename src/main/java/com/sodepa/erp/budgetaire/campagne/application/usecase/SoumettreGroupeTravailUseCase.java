package com.sodepa.erp.budgetaire.campagne.application.usecase;

import com.sodepa.erp.budgetaire.campagne.application.outputs.GroupeTravailOutput;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.GroupeTravailAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Présente la décision du groupe à la signature du DG (US-BUD-503). */
@Service
@RequiredArgsConstructor
public class SoumettreGroupeTravailUseCase implements UseCase<Integer, GroupeTravailOutput> {

    private final GroupeTravailAdapter adapter;

    @Override
    public GroupeTravailOutput execute(Integer input) {
        return adapter.soumettreGroupe(input);
    }
}
