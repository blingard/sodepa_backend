package com.sodepa.erp.budgetaire.caisse.application.usecase;

import com.sodepa.erp.budgetaire.caisse.application.outputs.CaisseOutput;
import com.sodepa.erp.budgetaire.caisse.infrastructure.adapter.CaisseBAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/** Encours de la caisse B de chaque structure. */
@Service
@RequiredArgsConstructor
public class ListerCaissesUseCase implements UseCase<Void, List<CaisseOutput>> {

    private final CaisseBAdapter adapter;

    @Override
    public List<CaisseOutput> execute(Void input) {
        return adapter.lister();
    }
}
