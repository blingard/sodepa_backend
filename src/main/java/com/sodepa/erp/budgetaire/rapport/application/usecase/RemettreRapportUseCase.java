package com.sodepa.erp.budgetaire.rapport.application.usecase;

import com.sodepa.erp.budgetaire.rapport.application.outputs.RapportDetailOutput;
import com.sodepa.erp.budgetaire.rapport.infrastructure.adapter.RapportAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

/** Remet un rapport et fige son contenu (US-BUD-404). */
@Service
@RequiredArgsConstructor
public class RemettreRapportUseCase implements UseCase<UUID, RapportDetailOutput> {

    private final RapportAdapter adapter;

    @Override
    public RapportDetailOutput execute(UUID input) {
        return adapter.remettreRapport(input);
    }
}
