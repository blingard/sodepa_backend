package com.sodepa.erp.budgetaire.engagement.application.usecase;

import com.sodepa.erp.budgetaire.engagement.application.inputs.RegleEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.RegleEngagementOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.EngagementAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Support, circuit et pièces d'une dépense envisagée (US-BUD-205). */
@Service
@RequiredArgsConstructor
public class ConsulterRegleEngagementUseCase implements UseCase<RegleEngagementInput, RegleEngagementOutput> {

    private final EngagementAdapter adapter;

    @Override
    public RegleEngagementOutput execute(RegleEngagementInput input) {
        return adapter.regle(input);
    }
}
