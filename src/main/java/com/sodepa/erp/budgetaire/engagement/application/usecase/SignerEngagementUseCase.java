package com.sodepa.erp.budgetaire.engagement.application.usecase;

import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.SignatureEngagementAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

/** Vise ou signe un bon d'engagement (US-BUD-207, 208). */
@Service
@RequiredArgsConstructor
public class SignerEngagementUseCase implements UseCase<UUID, EngagementDetailOutput> {

    private final SignatureEngagementAdapter adapter;

    @Override
    public EngagementDetailOutput execute(UUID input) {
        return adapter.signer(input);
    }
}
