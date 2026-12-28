package com.sodepa.erp.budgetaire.projet.application.usecase;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.projet.application.inputs.ExporterProjetInput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.AnnexeAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Exporte les annexes (US-BUD-514). */
@Service
@RequiredArgsConstructor
public class ExporterAnnexesUseCase implements UseCase<ExporterProjetInput, FichierExport> {

    private final AnnexeAdapter adapter;

    @Override
    public FichierExport execute(ExporterProjetInput input) {
        return adapter.exporterAnnexes(input);
    }
}
