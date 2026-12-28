package com.sodepa.erp.budgetaire.anomalie.application.usecase;

import com.sodepa.erp.budgetaire.anomalie.application.inputs.ListerAnomaliesInput;
import com.sodepa.erp.budgetaire.anomalie.application.outputs.AnomalieOutput;
import com.sodepa.erp.budgetaire.anomalie.infrastructure.adapter.AnomalieAdapter;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Liste les anomalies d'échange (RG-BUD-039). */
@Service
@RequiredArgsConstructor
public class ListerAnomaliesUseCase implements UseCase<ListerAnomaliesInput, PageRecord<AnomalieOutput>> {

    private final AnomalieAdapter adapter;

    @Override
    public PageRecord<AnomalieOutput> execute(ListerAnomaliesInput input) {
        return adapter.lister(input);
    }
}
