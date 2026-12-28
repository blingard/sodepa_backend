package com.sodepa.erp.budgetaire.engagement.application.usecase;

import com.sodepa.erp.budgetaire.engagement.application.inputs.ListerBonsCommandeInput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.BonCommandeOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.BonCommandeAdapter;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Liste les bons de commande (US-BUD-211). */
@Service
@RequiredArgsConstructor
public class ListerBonsCommandeUseCase implements UseCase<ListerBonsCommandeInput, PageRecord<BonCommandeOutput>> {

    private final BonCommandeAdapter adapter;

    @Override
    public PageRecord<BonCommandeOutput> execute(ListerBonsCommandeInput input) {
        return adapter.lister(input);
    }
}
