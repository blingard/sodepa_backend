package com.sodepa.erp.budgetaire.reallocation.application.usecase;

import com.sodepa.erp.budgetaire.reallocation.application.outputs.LigneReallouableOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.DemandeReallocationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/** Propose les lignes d'une réallocation (US-BUD-301). */
@Service
@RequiredArgsConstructor
public class ChercherLignesReallouablesUseCase implements UseCase<String, List<LigneReallouableOutput>> {

    private final DemandeReallocationAdapter adapter;

    @Override
    public List<LigneReallouableOutput> execute(String input) {
        return adapter.chercherLignes(input);
    }
}
