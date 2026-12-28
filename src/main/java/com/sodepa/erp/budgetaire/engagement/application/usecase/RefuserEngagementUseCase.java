package com.sodepa.erp.budgetaire.engagement.application.usecase;

import com.sodepa.erp.budgetaire.engagement.application.inputs.MotifEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.SignatureEngagementAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Refuse un bon, qui revient à son service (US-BUD-209). */
@Service
@RequiredArgsConstructor
public class RefuserEngagementUseCase implements UseCase<MotifEngagementInput, EngagementDetailOutput> {

    private final SignatureEngagementAdapter adapter;

    @Override
    public EngagementDetailOutput execute(MotifEngagementInput input) {
        return adapter.refuser(input);
    }
}
