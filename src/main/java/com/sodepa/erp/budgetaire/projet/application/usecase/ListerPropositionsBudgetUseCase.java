package com.sodepa.erp.budgetaire.projet.application.usecase;

import com.sodepa.erp.budgetaire.projet.application.outputs.PropositionResumeOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.PropositionAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/** Liste les propositions attendues (US-BUD-507, US-BUD-508). */
@Service
@RequiredArgsConstructor
public class ListerPropositionsBudgetUseCase implements UseCase<Integer, List<PropositionResumeOutput>> {

    private final PropositionAdapter adapter;

    @Override
    public List<PropositionResumeOutput> execute(Integer input) {
        return adapter.listerPropositions(input);
    }
}
