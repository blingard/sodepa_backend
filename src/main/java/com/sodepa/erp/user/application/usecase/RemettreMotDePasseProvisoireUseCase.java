package com.sodepa.erp.user.application.usecase;

import com.sodepa.erp.user.application.outputs.RemiseMotDePasseOutput;
import com.sodepa.erp.user.infrastructure.adapter.MotDePasseProvisoireAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Remet un mot de passe provisoire à un compte jamais activé (#219), ou en
 * demande la remise s'il est sensible (#224).
 */
@Service
@RequiredArgsConstructor
public class RemettreMotDePasseProvisoireUseCase implements UseCase<UUID, RemiseMotDePasseOutput> {

    private final MotDePasseProvisoireAdapter motDePasseProvisoireAdapter;

    @Override
    public RemiseMotDePasseOutput execute(UUID id) {
        return motDePasseProvisoireAdapter.remettre(id);
    }
}
