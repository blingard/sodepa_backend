package com.sodepa.erp.budgetaire.execution.application.usecase;

import com.sodepa.erp.budgetaire.execution.application.inputs.HistoriqueLigneInput;
import com.sodepa.erp.budgetaire.execution.application.outputs.MouvementLigneOutput;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.HistoriqueLigneAdapter;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Mouvements d'une ligne, du plus récent au plus ancien (US-BUD-114). */
@Service
@RequiredArgsConstructor
public class ConsulterHistoriqueLigneUseCase implements UseCase<HistoriqueLigneInput, PageRecord<MouvementLigneOutput>> {

    private final HistoriqueLigneAdapter adapter;

    @Override
    public PageRecord<MouvementLigneOutput> execute(HistoriqueLigneInput input) {
        return adapter.historique(input);
    }
}
