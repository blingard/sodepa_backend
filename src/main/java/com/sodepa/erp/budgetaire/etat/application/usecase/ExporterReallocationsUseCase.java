package com.sodepa.erp.budgetaire.etat.application.usecase;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.etat.application.inputs.ExporterListeInput;
import com.sodepa.erp.budgetaire.etat.infrastructure.adapter.EtatsDepensesAdapter;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.ListerReallocationsInput;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Exporte la liste des réallocations (US-BUD-308). */
@Service
@RequiredArgsConstructor
public class ExporterReallocationsUseCase implements UseCase<ExporterListeInput<ListerReallocationsInput>, FichierExport> {

    private final EtatsDepensesAdapter adapter;

    @Override
    public FichierExport execute(ExporterListeInput<ListerReallocationsInput> input) {
        return adapter.exporterReallocations(input);
    }
}
