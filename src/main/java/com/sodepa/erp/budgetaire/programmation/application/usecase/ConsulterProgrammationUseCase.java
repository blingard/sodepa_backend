package com.sodepa.erp.budgetaire.programmation.application.usecase;

import com.sodepa.erp.budgetaire.programmation.application.outputs.ProgrammationOutput;
import com.sodepa.erp.budgetaire.programmation.infrastructure.adapter.CdmtAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Consulte l'avancement des programmes et le CDMT consolidé (US-BUD-510). */
@Service
@RequiredArgsConstructor
public class ConsulterProgrammationUseCase implements UseCase<Integer, ProgrammationOutput> {

    private final CdmtAdapter adapter;

    @Override
    public ProgrammationOutput execute(Integer input) {
        return adapter.consulterProgrammation(input);
    }
}
