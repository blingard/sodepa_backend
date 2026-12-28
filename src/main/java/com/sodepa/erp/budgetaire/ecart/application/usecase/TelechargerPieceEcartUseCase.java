package com.sodepa.erp.budgetaire.ecart.application.usecase;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.ecart.infrastructure.adapter.EcartAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

/** Télécharge le justificatif d'un écart (US-BUD-403). */
@Service
@RequiredArgsConstructor
public class TelechargerPieceEcartUseCase implements UseCase<UUID, FichierExport> {

    private final EcartAdapter adapter;

    @Override
    public FichierExport execute(UUID input) {
        return adapter.piece(input);
    }
}
