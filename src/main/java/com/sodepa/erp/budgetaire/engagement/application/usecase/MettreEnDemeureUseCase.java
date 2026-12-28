package com.sodepa.erp.budgetaire.engagement.application.usecase;

import com.sodepa.erp.budgetaire.engagement.application.outputs.BonCommandeOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.BonCommandeAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

/** Met un fournisseur en demeure (RG-BUD-036). */
@Service
@RequiredArgsConstructor
public class MettreEnDemeureUseCase implements UseCase<UUID, BonCommandeOutput> {

    private final BonCommandeAdapter adapter;

    @Override
    public BonCommandeOutput execute(UUID input) {
        return adapter.mettreEnDemeure(input);
    }
}
