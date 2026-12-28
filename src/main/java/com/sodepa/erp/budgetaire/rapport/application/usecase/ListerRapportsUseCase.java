package com.sodepa.erp.budgetaire.rapport.application.usecase;

import com.sodepa.erp.budgetaire.rapport.application.inputs.ListerRapportsInput;
import com.sodepa.erp.budgetaire.rapport.application.outputs.RapportOutput;
import com.sodepa.erp.budgetaire.rapport.infrastructure.adapter.RapportAdapter;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Rapports du périmètre, les plus récents d'abord (US-BUD-404). */
@Service
@RequiredArgsConstructor
public class ListerRapportsUseCase implements UseCase<ListerRapportsInput, PageRecord<RapportOutput>> {

    private final RapportAdapter adapter;

    @Override
    public PageRecord<RapportOutput> execute(ListerRapportsInput input) {
        return adapter.listerRapports(input);
    }
}
