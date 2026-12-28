package com.sodepa.erp.budgetaire.programmation.application.usecase;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.programmation.application.inputs.ExporterCampagneInput;
import com.sodepa.erp.budgetaire.programmation.infrastructure.adapter.CdmtAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Exporte le CDMT consolidé (US-BUD-510). */
@Service
@RequiredArgsConstructor
public class ExporterCdmtConsolideUseCase implements UseCase<ExporterCampagneInput, FichierExport> {

    private final CdmtAdapter adapter;

    @Override
    public FichierExport execute(ExporterCampagneInput input) {
        return adapter.exporterCdmtConsolide(input);
    }
}
