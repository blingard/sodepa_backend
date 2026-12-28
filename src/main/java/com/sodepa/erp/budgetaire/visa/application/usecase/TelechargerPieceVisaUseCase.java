package com.sodepa.erp.budgetaire.visa.application.usecase;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.visa.infrastructure.adapter.VisaBudgetaireAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

/** Rend la pièce jointe à une demande de visa. */
@Service
@RequiredArgsConstructor
public class TelechargerPieceVisaUseCase implements UseCase<UUID, FichierExport> {

    private final VisaBudgetaireAdapter adapter;

    @Override
    public FichierExport execute(UUID input) {
        return adapter.document(input);
    }
}
