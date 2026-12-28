package com.sodepa.erp.budgetaire.engagement.application.usecase;

import com.sodepa.erp.budgetaire.engagement.application.inputs.JoindrePieceInput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.EngagementAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Joint une pièce à un bon (US-BUD-205). */
@Service
@RequiredArgsConstructor
public class JoindrePieceEngagementUseCase implements UseCase<JoindrePieceInput, EngagementDetailOutput> {

    private final EngagementAdapter adapter;

    @Override
    public EngagementDetailOutput execute(JoindrePieceInput input) {
        return adapter.joindrePiece(input);
    }
}
