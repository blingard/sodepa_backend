package com.sodepa.erp.budgetaire.transitoire.application.usecase;

import com.sodepa.erp.budgetaire.transitoire.application.inputs.AutoriserRegimeTransitoireInput;
import com.sodepa.erp.budgetaire.transitoire.application.outputs.RegimeTransitoireOutput;
import com.sodepa.erp.budgetaire.transitoire.infrastructure.adapter.RegimeTransitoireAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Autorise les dépenses obligatoires avant la décision exécutoire (US-BUD-223). */
@Service
@RequiredArgsConstructor
public class AutoriserRegimeTransitoireUseCase implements UseCase<AutoriserRegimeTransitoireInput, RegimeTransitoireOutput> {

    private final RegimeTransitoireAdapter adapter;

    @Override
    public RegimeTransitoireOutput execute(AutoriserRegimeTransitoireInput input) {
        return adapter.autoriser(input);
    }
}
