package com.sodepa.erp.budgetaire.engagement.application.usecase;

import com.sodepa.erp.budgetaire.engagement.application.outputs.PointControleOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.PointControleAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/** Liste de contrôle a priori, par type de dépense. */
@Service
@RequiredArgsConstructor
public class ListerPointsControleUseCase implements UseCase<Void, List<PointControleOutput>> {

    private final PointControleAdapter adapter;

    @Override
    public List<PointControleOutput> execute(Void input) {
        return adapter.lister();
    }
}
