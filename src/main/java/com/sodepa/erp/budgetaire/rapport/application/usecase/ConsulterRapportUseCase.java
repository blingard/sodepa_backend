package com.sodepa.erp.budgetaire.rapport.application.usecase;

import com.sodepa.erp.budgetaire.rapport.application.outputs.RapportDetailOutput;
import com.sodepa.erp.budgetaire.rapport.infrastructure.adapter.RapportAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

/** Contenu d'un rapport (US-BUD-404 à US-BUD-406). */
@Service
@RequiredArgsConstructor
public class ConsulterRapportUseCase implements UseCase<UUID, RapportDetailOutput> {

    private final RapportAdapter adapter;

    @Override
    public RapportDetailOutput execute(UUID input) {
        return adapter.consulterRapport(input);
    }
}
