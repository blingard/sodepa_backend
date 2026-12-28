package com.sodepa.erp.budgetaire.paiement.application.usecase;

import com.sodepa.erp.budgetaire.paiement.application.outputs.PaiementOutput;
import com.sodepa.erp.budgetaire.paiement.infrastructure.adapter.PaiementAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/** Paiements constatés sur un bon d'engagement. */
@Service
@RequiredArgsConstructor
public class ListerPaiementsUseCase implements UseCase<UUID, List<PaiementOutput>> {

    private final PaiementAdapter adapter;

    @Override
    public List<PaiementOutput> execute(UUID input) {
        return adapter.lister(input);
    }
}
