package com.sodepa.erp.budgetaire.indicateur.application.usecase;

import com.sodepa.erp.budgetaire.indicateur.application.inputs.IndicateursInput;
import com.sodepa.erp.budgetaire.indicateur.application.outputs.IndicateurSuiviOutput;
import com.sodepa.erp.budgetaire.indicateur.infrastructure.adapter.IndicateurAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/** Indicateurs du plan et leurs valeurs à la fin d'un trimestre (US-BUD-406). */
@Service
@RequiredArgsConstructor
public class ListerIndicateursUseCase implements UseCase<IndicateursInput, List<IndicateurSuiviOutput>> {

    private final IndicateurAdapter adapter;

    @Override
    public List<IndicateurSuiviOutput> execute(IndicateursInput input) {
        return adapter.listerIndicateurs(input);
    }
}
