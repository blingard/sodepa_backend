package com.sodepa.erp.budgetaire.parametre.application.usecase;

import com.sodepa.erp.budgetaire.commun.DemandeBudgetaireOutput;
import com.sodepa.erp.budgetaire.parametre.application.outputs.ValeurParametreOutput;
import com.sodepa.erp.budgetaire.parametre.infrastructure.adapter.ParametreBudgetaireAdapter;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

/** Demandes sur les paramètres que l'appelant peut trancher. */
@Service
@RequiredArgsConstructor
public class ListerDemandesParametreEnAttenteUseCase implements UseCase<Pageable, PageRecord<DemandeBudgetaireOutput<ValeurParametreOutput>>> {

    private final ParametreBudgetaireAdapter adapter;

    @Override
    public PageRecord<DemandeBudgetaireOutput<ValeurParametreOutput>> execute(Pageable input) {
        return adapter.demandesEnAttente(input);
    }
}
