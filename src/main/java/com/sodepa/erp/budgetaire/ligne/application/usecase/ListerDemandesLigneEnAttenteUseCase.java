package com.sodepa.erp.budgetaire.ligne.application.usecase;

import com.sodepa.erp.budgetaire.commun.DemandeBudgetaireOutput;
import com.sodepa.erp.budgetaire.ligne.application.outputs.LigneBudgetaireOutput;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

/** Demandes sur les lignes que l'appelant peut trancher. */
@Service
@RequiredArgsConstructor
public class ListerDemandesLigneEnAttenteUseCase implements UseCase<Pageable, PageRecord<DemandeBudgetaireOutput<LigneBudgetaireOutput>>> {

    private final LigneBudgetaireAdapter adapter;

    @Override
    public PageRecord<DemandeBudgetaireOutput<LigneBudgetaireOutput>> execute(Pageable input) {
        return adapter.demandesEnAttente(input);
    }
}
