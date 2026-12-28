package com.sodepa.erp.budgetaire.projet.application.usecase;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.projet.application.inputs.ExporterComparaisonInput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.ComparaisonAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Exporte une comparaison (US-BUD-513). */
@Service
@RequiredArgsConstructor
public class ExporterComparaisonUseCase implements UseCase<ExporterComparaisonInput, FichierExport> {

    private final ComparaisonAdapter adapter;

    @Override
    public FichierExport execute(ExporterComparaisonInput input) {
        return adapter.exporterComparaison(input);
    }
}
