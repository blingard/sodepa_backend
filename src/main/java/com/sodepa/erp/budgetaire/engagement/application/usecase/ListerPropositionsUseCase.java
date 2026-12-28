package com.sodepa.erp.budgetaire.engagement.application.usecase;

import com.sodepa.erp.budgetaire.engagement.application.outputs.PropositionOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.PropositionEngagementAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/** Dépenses attribuées à engager (US-BUD-242). */
@Service
@RequiredArgsConstructor
public class ListerPropositionsUseCase implements UseCase<Void, List<PropositionOutput>> {

    private final PropositionEngagementAdapter adapter;

    @Override
    public List<PropositionOutput> execute(Void input) {
        return adapter.propositions();
    }
}
