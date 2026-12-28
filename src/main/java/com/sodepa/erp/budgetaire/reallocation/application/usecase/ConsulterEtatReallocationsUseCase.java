package com.sodepa.erp.budgetaire.reallocation.application.usecase;

import com.sodepa.erp.budgetaire.reallocation.application.outputs.EtatReallocationsOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.ConsultationReallocationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** État consolidé des réallocations (US-BUD-308). */
@Service
@RequiredArgsConstructor
public class ConsulterEtatReallocationsUseCase implements UseCase<Integer, EtatReallocationsOutput> {

    private final ConsultationReallocationAdapter adapter;

    @Override
    public EtatReallocationsOutput execute(Integer input) {
        return adapter.etatConsolide(input);
    }
}
