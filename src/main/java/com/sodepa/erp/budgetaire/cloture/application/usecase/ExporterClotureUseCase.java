package com.sodepa.erp.budgetaire.cloture.application.usecase;

import com.sodepa.erp.budgetaire.cloture.application.inputs.ExporterClotureInput;
import com.sodepa.erp.budgetaire.cloture.infrastructure.adapter.ClotureAdapter;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** État des restes en Excel ou en PDF (US-BUD-407). */
@Service
@RequiredArgsConstructor
public class ExporterClotureUseCase implements UseCase<ExporterClotureInput, FichierExport> {

    private final ClotureAdapter adapter;

    @Override
    public FichierExport execute(ExporterClotureInput input) {
        return adapter.exporterCloture(input);
    }
}
