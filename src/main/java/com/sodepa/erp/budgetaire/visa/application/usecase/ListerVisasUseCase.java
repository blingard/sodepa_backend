package com.sodepa.erp.budgetaire.visa.application.usecase;

import com.sodepa.erp.budgetaire.visa.application.inputs.ListerVisasInput;
import com.sodepa.erp.budgetaire.visa.application.outputs.VisaOutput;
import com.sodepa.erp.budgetaire.visa.infrastructure.adapter.VisaBudgetaireAdapter;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Liste les visas du périmètre, dont les mises de côté anciennes (US-BUD-202). */
@Service
@RequiredArgsConstructor
public class ListerVisasUseCase implements UseCase<ListerVisasInput, PageRecord<VisaOutput>> {

    private final VisaBudgetaireAdapter adapter;

    @Override
    public PageRecord<VisaOutput> execute(ListerVisasInput input) {
        return adapter.lister(input);
    }
}
