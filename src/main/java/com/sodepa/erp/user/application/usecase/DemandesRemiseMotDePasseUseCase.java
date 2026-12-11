package com.sodepa.erp.user.application.usecase;

import com.sodepa.erp.user.application.outputs.DemandeRemiseMotDePasseOutput;
import com.sodepa.erp.user.infrastructure.adapter.MotDePasseProvisoireAdapter;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

/**
 * Demandes de remise de mot de passe provisoire que l'appelant peut trancher (#224).
 */
@Service
@RequiredArgsConstructor
public class DemandesRemiseMotDePasseUseCase implements UseCase<Pageable, PageRecord<DemandeRemiseMotDePasseOutput>> {

    private final MotDePasseProvisoireAdapter motDePasseProvisoireAdapter;

    @Override
    public PageRecord<DemandeRemiseMotDePasseOutput> execute(Pageable pageable) {
        return motDePasseProvisoireAdapter.aValider(pageable);
    }
}
