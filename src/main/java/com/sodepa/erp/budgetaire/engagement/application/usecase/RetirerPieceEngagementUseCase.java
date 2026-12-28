package com.sodepa.erp.budgetaire.engagement.application.usecase;

import com.sodepa.erp.budgetaire.engagement.application.inputs.PieceEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.EngagementAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Retire une pièce d'un bon établi. */
@Service
@RequiredArgsConstructor
public class RetirerPieceEngagementUseCase implements UseCase<PieceEngagementInput, EngagementDetailOutput> {

    private final EngagementAdapter adapter;

    @Override
    public EngagementDetailOutput execute(PieceEngagementInput input) {
        return adapter.retirerPiece(input);
    }
}
