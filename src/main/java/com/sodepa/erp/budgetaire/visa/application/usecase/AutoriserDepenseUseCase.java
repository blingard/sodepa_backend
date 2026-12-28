package com.sodepa.erp.budgetaire.visa.application.usecase;

import com.sodepa.erp.budgetaire.visa.application.outputs.VisaOutput;
import com.sodepa.erp.budgetaire.visa.infrastructure.adapter.VisaBudgetaireAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

/** Autorise une réparation ou une étude visée (F-BUD-015). */
@Service
@RequiredArgsConstructor
public class AutoriserDepenseUseCase implements UseCase<UUID, VisaOutput> {

    private final VisaBudgetaireAdapter adapter;

    @Override
    public VisaOutput execute(UUID input) {
        return adapter.autoriser(input);
    }
}
