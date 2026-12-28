package com.sodepa.erp.budgetaire.projet.application.usecase;

import com.sodepa.erp.budgetaire.projet.application.inputs.ComparerVersionsInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.ComparaisonOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.ComparaisonAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Compare deux versions d'un budget (US-BUD-513). */
@Service
@RequiredArgsConstructor
public class ComparerVersionsUseCase implements UseCase<ComparerVersionsInput, ComparaisonOutput> {

    private final ComparaisonAdapter adapter;

    @Override
    public ComparaisonOutput execute(ComparerVersionsInput input) {
        return adapter.comparerVersions(input);
    }
}
