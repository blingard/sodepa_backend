package com.sodepa.erp.budgetaire.alerte.infrastructure.adapter;

import com.sodepa.erp.budgetaire.execution.application.OperationEnregistree;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Lance le contrôle des seuils une fois l'opération validée, dans sa propre
 * transaction : une alerte manquée ne défait pas une dépense enregistrée.
 */
@Component
@Slf4j
public class EcouteConsommation {

    private final AlerteConsommation alertes;
    private final TransactionTemplate aPart;

    public EcouteConsommation(AlerteConsommation alertes, PlatformTransactionManager transactions) {
        this.alertes = alertes;
        this.aPart = new TransactionTemplate(transactions);
        this.aPart.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void operationEnregistree(OperationEnregistree operation) {
        try {
            aPart.executeWithoutResult(t -> alertes.controler(operation));
        } catch (RuntimeException e) {
            log.warn("Alerte de consommation non envoyée pour l'opération {}.", operation.operationId(), e);
        }
    }
}
