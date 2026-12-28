package com.sodepa.erp.budgetaire.engagement.application.usecase;

import com.sodepa.erp.budgetaire.engagement.application.outputs.RepriseOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.EngagementAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/** Tranches de marchés à engager sur une année (US-BUD-212). */
@Service
@RequiredArgsConstructor
public class ListerReprisesUseCase implements UseCase<Integer, List<RepriseOutput>> {

    private final EngagementAdapter adapter;

    @Override
    public List<RepriseOutput> execute(Integer input) {
        return adapter.reprises(input);
    }
}
