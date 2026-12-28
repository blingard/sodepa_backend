package com.sodepa.erp.budgetaire.programmation.application.usecase;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.programmation.application.inputs.ExporterCampagneInput;
import com.sodepa.erp.budgetaire.programmation.infrastructure.adapter.PerformanceAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Exporte le projet de performance annuel consolidé (US-BUD-510). */
@Service
@RequiredArgsConstructor
public class ExporterPpaUseCase implements UseCase<ExporterCampagneInput, FichierExport> {

    private final PerformanceAdapter adapter;

    @Override
    public FichierExport execute(ExporterCampagneInput input) {
        return adapter.exporterPpa(input);
    }
}
