package com.sodepa.erp.budgetaire.reallocation.application.usecase;

import com.sodepa.erp.budgetaire.reallocation.application.inputs.ListerReallocationsInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.ConsultationReallocationAdapter;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Liste les demandes de réallocation (US-BUD-308). */
@Service
@RequiredArgsConstructor
public class ListerReallocationsUseCase implements UseCase<ListerReallocationsInput, PageRecord<ReallocationOutput>> {

    private final ConsultationReallocationAdapter adapter;

    @Override
    public PageRecord<ReallocationOutput> execute(ListerReallocationsInput input) {
        return adapter.lister(input);
    }
}
