package com.sodepa.erp.budgetaire.programmation.application.usecase;

import com.sodepa.erp.budgetaire.programmation.application.inputs.ReviserCdmtInput;
import com.sodepa.erp.budgetaire.programmation.application.outputs.CdmtOutput;
import com.sodepa.erp.budgetaire.programmation.infrastructure.adapter.CdmtAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Enregistre le CDMT révisé d'un programme (US-BUD-505). */
@Service
@RequiredArgsConstructor
public class ReviserCdmtUseCase implements UseCase<ReviserCdmtInput, CdmtOutput> {

    private final CdmtAdapter adapter;

    @Override
    public CdmtOutput execute(ReviserCdmtInput input) {
        return adapter.reviserCdmt(input);
    }
}
