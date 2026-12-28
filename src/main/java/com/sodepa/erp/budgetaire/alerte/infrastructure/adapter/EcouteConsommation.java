package com.sodepa.erp.budgetaire.alerte.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.ActionApresValidation;
import com.sodepa.erp.budgetaire.execution.application.OperationEnregistree;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Lance le contrôle des seuils une fois l'opération validée : une alerte manquée ne défait pas une dépense. */
@Component
@RequiredArgsConstructor
public class EcouteConsommation {

    private final AlerteConsommation alertes;
    private final ActionApresValidation apresValidation;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void operationEnregistree(OperationEnregistree operation) {
        apresValidation.executer("alerte de consommation de l'opération " + operation.operationId(),
                () -> alertes.controler(operation), () -> { });
    }
}
