package com.sodepa.erp.budgetaire.campagne.application.usecase;

import com.sodepa.erp.budgetaire.campagne.application.outputs.CampagneResumeOutput;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.CampagneAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/** Liste les campagnes (US-BUD-502). */
@Service
@RequiredArgsConstructor
public class ListerCampagnesUseCase implements UseCase<Void, List<CampagneResumeOutput>> {

    private final CampagneAdapter adapter;

    @Override
    public List<CampagneResumeOutput> execute(Void input) {
        return adapter.listerCampagnes();
    }
}
