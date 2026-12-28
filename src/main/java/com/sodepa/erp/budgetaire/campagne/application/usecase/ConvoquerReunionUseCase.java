package com.sodepa.erp.budgetaire.campagne.application.usecase;

import com.sodepa.erp.budgetaire.campagne.application.inputs.ConvoquerReunionInput;
import com.sodepa.erp.budgetaire.campagne.application.outputs.GroupeTravailOutput;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.GroupeTravailAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Convoque une réunion du groupe de travail (US-BUD-503). */
@Service
@RequiredArgsConstructor
public class ConvoquerReunionUseCase implements UseCase<ConvoquerReunionInput, GroupeTravailOutput> {

    private final GroupeTravailAdapter adapter;

    @Override
    public GroupeTravailOutput execute(ConvoquerReunionInput input) {
        return adapter.convoquerReunion(input);
    }
}
