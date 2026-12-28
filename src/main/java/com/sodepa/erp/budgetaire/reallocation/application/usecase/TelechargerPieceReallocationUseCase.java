package com.sodepa.erp.budgetaire.reallocation.application.usecase;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.PieceReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.ConsultationReallocationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Rend une pièce du dossier (US-BUD-308). */
@Service
@RequiredArgsConstructor
public class TelechargerPieceReallocationUseCase implements UseCase<PieceReallocationInput, FichierExport> {

    private final ConsultationReallocationAdapter adapter;

    @Override
    public FichierExport execute(PieceReallocationInput input) {
        return adapter.telechargerPiece(input);
    }
}
