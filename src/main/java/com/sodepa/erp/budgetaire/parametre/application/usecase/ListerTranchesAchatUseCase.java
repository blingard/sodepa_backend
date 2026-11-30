package com.sodepa.erp.budgetaire.parametre.application.usecase;

import com.sodepa.erp.budgetaire.parametre.application.outputs.TrancheAchatOutput;
import com.sodepa.erp.budgetaire.parametre.infrastructure.adapter.ParametreBudgetaireAdapter;
import com.sodepa.erp.utils.UseCase;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Les tranches d'achat à une date. */
@Service
@RequiredArgsConstructor
public class ListerTranchesAchatUseCase implements UseCase<LocalDate, List<TrancheAchatOutput>> {

    private final ParametreBudgetaireAdapter adapter;

    @Override
    public List<TrancheAchatOutput> execute(LocalDate input) {
        return adapter.tranchesAchat(input);
    }
}
