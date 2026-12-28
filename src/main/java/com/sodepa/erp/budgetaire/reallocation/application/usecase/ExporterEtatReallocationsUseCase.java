package com.sodepa.erp.budgetaire.reallocation.application.usecase;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.ExporterEtatInput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.ConsultationReallocationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Exporte l'état consolidé (US-BUD-308). */
@Service
@RequiredArgsConstructor
public class ExporterEtatReallocationsUseCase implements UseCase<ExporterEtatInput, FichierExport> {

    private final ConsultationReallocationAdapter adapter;

    @Override
    public FichierExport execute(ExporterEtatInput input) {
        return adapter.exporterEtat(input);
    }
}
