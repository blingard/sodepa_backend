package com.sodepa.erp.budgetaire.reallocation.application.usecase;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.etat.application.inputs.ExporterListeInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.ListerLignesVersionInput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.VersionsBudgetAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Exporte une version du budget (US-BUD-307). */
@Service
@RequiredArgsConstructor
public class ExporterLignesVersionUseCase implements UseCase<ExporterListeInput<ListerLignesVersionInput>, FichierExport> {

    private final VersionsBudgetAdapter adapter;

    @Override
    public FichierExport execute(ExporterListeInput<ListerLignesVersionInput> input) {
        return adapter.exporterLignesVersion(input);
    }
}
