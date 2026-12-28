package com.sodepa.erp.budgetaire.reallocation.application.usecase;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.ExporterTableauInput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.ConsultationReallocationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Exporte le tableau rectifié (US-BUD-307). */
@Service
@RequiredArgsConstructor
public class ExporterTableauRectifieUseCase implements UseCase<ExporterTableauInput, FichierExport> {

    private final ConsultationReallocationAdapter adapter;

    @Override
    public FichierExport execute(ExporterTableauInput input) {
        return adapter.exporterTableau(input);
    }
}
