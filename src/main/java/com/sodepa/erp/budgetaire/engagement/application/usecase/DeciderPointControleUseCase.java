package com.sodepa.erp.budgetaire.engagement.application.usecase;

import com.sodepa.erp.budgetaire.commun.DeciderDemandeInput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.PointControleAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Tranche une demande sur la liste de contrôle. */
@Service
@RequiredArgsConstructor
public class DeciderPointControleUseCase implements UseCase<DeciderDemandeInput, Void> {

    private final PointControleAdapter adapter;

    @Override
    public Void execute(DeciderDemandeInput input) {
        adapter.decider(input);
        return null;
    }
}
