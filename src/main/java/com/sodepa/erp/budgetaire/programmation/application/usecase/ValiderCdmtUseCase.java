package com.sodepa.erp.budgetaire.programmation.application.usecase;

import com.sodepa.erp.budgetaire.programmation.application.inputs.DossierProgrammeInput;
import com.sodepa.erp.budgetaire.programmation.application.outputs.CdmtOutput;
import com.sodepa.erp.budgetaire.programmation.infrastructure.adapter.CdmtAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Valide un CDMT au nom du groupe de travail (US-BUD-505). */
@Service
@RequiredArgsConstructor
public class ValiderCdmtUseCase implements UseCase<DossierProgrammeInput, CdmtOutput> {

    private final CdmtAdapter adapter;

    @Override
    public CdmtOutput execute(DossierProgrammeInput input) {
        return adapter.validerCdmt(input);
    }
}
