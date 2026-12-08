package com.sodepa.erp.user.application.usecase;

import com.sodepa.erp.user.application.inputs.DeciderRemiseMotDePasseInput;
import com.sodepa.erp.user.application.outputs.RemiseMotDePasseOutput;
import com.sodepa.erp.user.infrastructure.adapter.MotDePasseProvisoireAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Valide ou rejette la remise du mot de passe provisoire d'un compte sensible (#224).
 */
@Service
@RequiredArgsConstructor
public class DeciderRemiseMotDePasseUseCase implements UseCase<DeciderRemiseMotDePasseInput, RemiseMotDePasseOutput> {

    private final MotDePasseProvisoireAdapter motDePasseProvisoireAdapter;

    @Override
    public RemiseMotDePasseOutput execute(DeciderRemiseMotDePasseInput input) {
        return motDePasseProvisoireAdapter.decider(input.requestId(), input.decision(), input.notes());
    }
}
