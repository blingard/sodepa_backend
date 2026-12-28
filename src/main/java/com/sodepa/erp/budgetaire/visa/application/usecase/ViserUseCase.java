package com.sodepa.erp.budgetaire.visa.application.usecase;

import com.sodepa.erp.budgetaire.visa.application.outputs.VisaOutput;
import com.sodepa.erp.budgetaire.visa.infrastructure.adapter.VisaBudgetaireAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

/** Vise une demande et met le crédit de côté (US-BUD-201). */
@Service
@RequiredArgsConstructor
public class ViserUseCase implements UseCase<UUID, VisaOutput> {

    private final VisaBudgetaireAdapter adapter;

    @Override
    public VisaOutput execute(UUID input) {
        return adapter.viser(input);
    }
}
