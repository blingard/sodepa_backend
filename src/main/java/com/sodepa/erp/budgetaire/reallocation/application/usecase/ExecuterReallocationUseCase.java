package com.sodepa.erp.budgetaire.reallocation.application.usecase;

import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationDetailOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.ExecutionReallocationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

/** Exécute une réallocation décidée (US-BUD-307). */
@Service
@RequiredArgsConstructor
public class ExecuterReallocationUseCase implements UseCase<UUID, ReallocationDetailOutput> {

    private final ExecutionReallocationAdapter adapter;

    @Override
    public ReallocationDetailOutput execute(UUID input) {
        return adapter.executer(input);
    }
}
