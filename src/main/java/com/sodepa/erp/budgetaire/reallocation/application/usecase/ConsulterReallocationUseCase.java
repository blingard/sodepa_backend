package com.sodepa.erp.budgetaire.reallocation.application.usecase;

import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationDetailOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.ConsultationReallocationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

/** Ouvre le dossier d'une réallocation (US-BUD-308). */
@Service
@RequiredArgsConstructor
public class ConsulterReallocationUseCase implements UseCase<UUID, ReallocationDetailOutput> {

    private final ConsultationReallocationAdapter adapter;

    @Override
    public ReallocationDetailOutput execute(UUID input) {
        return adapter.consulter(input);
    }
}
