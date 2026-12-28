package com.sodepa.erp.budgetaire.reallocation.application.usecase;

import com.sodepa.erp.budgetaire.reallocation.application.inputs.ListerLignesVersionInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.LigneVersionOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.VersionsBudgetAdapter;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Lignes d'une version du budget (US-BUD-307). */
@Service
@RequiredArgsConstructor
public class ListerLignesVersionUseCase implements UseCase<ListerLignesVersionInput, PageRecord<LigneVersionOutput>> {

    private final VersionsBudgetAdapter adapter;

    @Override
    public PageRecord<LigneVersionOutput> execute(ListerLignesVersionInput input) {
        return adapter.listerLignesVersion(input);
    }
}
