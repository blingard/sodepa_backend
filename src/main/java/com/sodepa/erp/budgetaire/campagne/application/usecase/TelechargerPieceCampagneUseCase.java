package com.sodepa.erp.budgetaire.campagne.application.usecase;

import com.sodepa.erp.budgetaire.campagne.application.inputs.PieceCampagneInput;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.CampagneAdapter;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Rend une pièce de la campagne. */
@Service
@RequiredArgsConstructor
public class TelechargerPieceCampagneUseCase implements UseCase<PieceCampagneInput, FichierExport> {

    private final CampagneAdapter adapter;

    @Override
    public FichierExport execute(PieceCampagneInput input) {
        return adapter.telechargerPiece(input);
    }
}
