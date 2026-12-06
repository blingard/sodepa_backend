package com.sodepa.erp.user.application.usecase;

import com.sodepa.erp.user.application.outputs.HabilitationOutput;
import com.sodepa.erp.user.infrastructure.adapter.UserAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/**
 * Habilitations effectives d'un compte, avec leur provenance.
 */
@Service
@RequiredArgsConstructor
public class GetHabilitationsUtilisateurUseCase implements UseCase<UUID, List<HabilitationOutput>> {

    private final UserAdapter userAdapter;

    @Override
    public List<HabilitationOutput> execute(UUID id) {
        return userAdapter.habilitations(id);
    }
}
