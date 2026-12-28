package com.sodepa.erp.budgetaire.recette.application.usecase;

import com.sodepa.erp.budgetaire.recette.application.inputs.ListerEncaissementsInput;
import com.sodepa.erp.budgetaire.recette.application.outputs.EncaissementOutput;
import com.sodepa.erp.budgetaire.recette.infrastructure.adapter.EncaissementAdapter;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Liste les encaissements (US-BUD-401). */
@Service
@RequiredArgsConstructor
public class ListerEncaissementsUseCase implements UseCase<ListerEncaissementsInput, PageRecord<EncaissementOutput>> {

    private final EncaissementAdapter adapter;

    @Override
    public PageRecord<EncaissementOutput> execute(ListerEncaissementsInput input) {
        return adapter.lister(input);
    }
}
