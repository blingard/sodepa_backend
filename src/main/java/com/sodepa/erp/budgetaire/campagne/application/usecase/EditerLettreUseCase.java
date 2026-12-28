package com.sodepa.erp.budgetaire.campagne.application.usecase;

import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.CampagneAdapter;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Édite la lettre-circulaire (US-BUD-501). */
@Service
@RequiredArgsConstructor
public class EditerLettreUseCase implements UseCase<Integer, FichierExport> {

    private final CampagneAdapter adapter;

    @Override
    public FichierExport execute(Integer input) {
        return adapter.editerLettre(input);
    }
}
