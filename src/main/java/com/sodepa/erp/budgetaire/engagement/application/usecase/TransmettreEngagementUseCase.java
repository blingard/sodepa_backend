package com.sodepa.erp.budgetaire.engagement.application.usecase;

import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.EngagementAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

/** Transmet un bon à la signature (US-BUD-207). */
@Service
@RequiredArgsConstructor
public class TransmettreEngagementUseCase implements UseCase<UUID, EngagementDetailOutput> {

    private final EngagementAdapter adapter;

    @Override
    public EngagementDetailOutput execute(UUID input) {
        return adapter.transmettre(input);
    }
}
