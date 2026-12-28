package com.sodepa.erp.budgetaire.indicateur.application.usecase;

import com.sodepa.erp.budgetaire.indicateur.application.inputs.SaisirValeurIndicateurInput;
import com.sodepa.erp.budgetaire.indicateur.application.outputs.IndicateurSuiviOutput;
import com.sodepa.erp.budgetaire.indicateur.infrastructure.adapter.IndicateurAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Saisit la valeur atteinte d'un indicateur (US-BUD-406). */
@Service
@RequiredArgsConstructor
public class SaisirValeurIndicateurUseCase implements UseCase<SaisirValeurIndicateurInput, IndicateurSuiviOutput> {

    private final IndicateurAdapter adapter;

    @Override
    public IndicateurSuiviOutput execute(SaisirValeurIndicateurInput input) {
        return adapter.saisirValeur(input);
    }
}
