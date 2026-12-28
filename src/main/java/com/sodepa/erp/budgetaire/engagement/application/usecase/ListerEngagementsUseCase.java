package com.sodepa.erp.budgetaire.engagement.application.usecase;

import com.sodepa.erp.budgetaire.engagement.application.inputs.ListerEngagementsInput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.EngagementAdapter;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Liste les bons d'engagement du périmètre. */
@Service
@RequiredArgsConstructor
public class ListerEngagementsUseCase implements UseCase<ListerEngagementsInput, PageRecord<EngagementOutput>> {

    private final EngagementAdapter adapter;

    @Override
    public PageRecord<EngagementOutput> execute(ListerEngagementsInput input) {
        return adapter.lister(input);
    }
}
