package com.sodepa.erp.budgetaire.engagement.application.usecase;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.EditionEngagementAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

/** Édite le bon de commande d'un bon d'engagement (US-BUD-210). */
@Service
@RequiredArgsConstructor
public class EditerBonCommandeUseCase implements UseCase<UUID, FichierExport> {

    private final EditionEngagementAdapter adapter;

    @Override
    public FichierExport execute(UUID input) {
        return adapter.editerCommande(input);
    }
}
