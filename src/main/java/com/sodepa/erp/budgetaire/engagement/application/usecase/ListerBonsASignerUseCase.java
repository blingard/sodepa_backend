package com.sodepa.erp.budgetaire.engagement.application.usecase;

import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.SignatureEngagementAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/** Bons qui attendent la décision de l'utilisateur (US-BUD-207, 208). */
@Service
@RequiredArgsConstructor
public class ListerBonsASignerUseCase implements UseCase<Void, List<EngagementOutput>> {

    private final SignatureEngagementAdapter adapter;

    @Override
    public List<EngagementOutput> execute(Void input) {
        return adapter.aSigner();
    }
}
