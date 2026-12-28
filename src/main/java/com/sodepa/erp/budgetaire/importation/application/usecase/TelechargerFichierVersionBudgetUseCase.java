package com.sodepa.erp.budgetaire.importation.application.usecase;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.importation.infrastructure.adapter.ImportBudgetAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

/** Classeur d'une version importée (US-BUD-111). */
@Service
@RequiredArgsConstructor
public class TelechargerFichierVersionBudgetUseCase implements UseCase<UUID, FichierExport> {

    private final ImportBudgetAdapter adapter;

    @Override
    public FichierExport execute(UUID input) {
        return adapter.fichier(input);
    }
}
