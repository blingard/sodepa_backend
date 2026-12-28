package com.sodepa.erp.budgetaire.engagement.application.usecase;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.engagement.application.inputs.PieceEngagementInput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.EngagementAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Rend une pièce d'un bon. */
@Service
@RequiredArgsConstructor
public class TelechargerPieceEngagementUseCase implements UseCase<PieceEngagementInput, FichierExport> {

    private final EngagementAdapter adapter;

    @Override
    public FichierExport execute(PieceEngagementInput input) {
        return adapter.telechargerPiece(input);
    }
}
