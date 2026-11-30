package com.sodepa.erp.budgetaire.ligne.application.usecase;

import com.sodepa.erp.budgetaire.ligne.application.outputs.LigneBudgetaireOutput;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;
/** Fiche d'une ligne, avec ses montants. */
@Service
@RequiredArgsConstructor
public class ConsulterLigneUseCase implements UseCase<UUID, LigneBudgetaireOutput> {

    private final LigneBudgetaireAdapter adapter;

    @Override
    public LigneBudgetaireOutput execute(UUID input) {
        return adapter.consulter(input);
    }
}
