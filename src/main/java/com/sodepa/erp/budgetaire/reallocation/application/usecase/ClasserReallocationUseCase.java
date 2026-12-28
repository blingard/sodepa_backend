package com.sodepa.erp.budgetaire.reallocation.application.usecase;

import com.sodepa.erp.budgetaire.reallocation.application.inputs.ClasserReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ClassementOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.DemandeReallocationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Simule le niveau d'une demande (US-BUD-303). */
@Service
@RequiredArgsConstructor
public class ClasserReallocationUseCase implements UseCase<ClasserReallocationInput, ClassementOutput> {

    private final DemandeReallocationAdapter adapter;

    @Override
    public ClassementOutput execute(ClasserReallocationInput input) {
        return adapter.classer(input);
    }
}
