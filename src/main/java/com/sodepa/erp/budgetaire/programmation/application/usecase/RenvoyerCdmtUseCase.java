package com.sodepa.erp.budgetaire.programmation.application.usecase;

import com.sodepa.erp.budgetaire.programmation.application.inputs.RenvoyerDossierInput;
import com.sodepa.erp.budgetaire.programmation.application.outputs.CdmtOutput;
import com.sodepa.erp.budgetaire.programmation.infrastructure.adapter.CdmtAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Renvoie un CDMT au chef de programme (US-BUD-505). */
@Service
@RequiredArgsConstructor
public class RenvoyerCdmtUseCase implements UseCase<RenvoyerDossierInput, CdmtOutput> {

    private final CdmtAdapter adapter;

    @Override
    public CdmtOutput execute(RenvoyerDossierInput input) {
        return adapter.renvoyerCdmt(input);
    }
}
