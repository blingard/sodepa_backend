package com.sodepa.erp.user.application.usecase;

import com.sodepa.erp.user.application.outputs.FinInitialisationOutput;
import com.sodepa.erp.user.infrastructure.adapter.FinInitialisationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Fin du démarrage d'une base : désactivation des comptes racines (RG-HAB-011).
 */
@Service
@RequiredArgsConstructor
public class TerminerInitialisationUseCase implements UseCase<Void, FinInitialisationOutput> {

    private final FinInitialisationAdapter finInitialisationAdapter;

    @Override
    public FinInitialisationOutput execute(Void input) {
        return finInitialisationAdapter.terminer();
    }
}
