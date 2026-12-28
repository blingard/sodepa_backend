package com.sodepa.erp.budgetaire.reallocation.application.usecase;

import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.ConsultationReallocationAdapter;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

/** Boîte de réception des réallocations (US-BUD-304). */
@Service
@RequiredArgsConstructor
public class ListerReallocationsATraiterUseCase implements UseCase<Pageable, PageRecord<ReallocationOutput>> {

    private final ConsultationReallocationAdapter adapter;

    @Override
    public PageRecord<ReallocationOutput> execute(Pageable input) {
        return adapter.aTraiter(input);
    }
}
