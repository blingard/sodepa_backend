package com.sodepa.erp.budgetaire.commun;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Exécute une suite dans sa propre transaction, une fois l'opération d'origine
 * validée : son échec ne défait rien, il se signale (RG-BUD-039).
 */
@Component
@Slf4j
public class ActionApresValidation {

    private final TransactionTemplate aPart;

    public ActionApresValidation(PlatformTransactionManager transactions) {
        this.aPart = new TransactionTemplate(transactions);
        this.aPart.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * @param quoi    ce qui s'exécute, pour le journal
     * @param signaler enregistre l'échec, dans une autre transaction encore
     */
    public void executer(String quoi, Runnable action, Runnable signaler) {
        try {
            aPart.executeWithoutResult(t -> action.run());
        } catch (RuntimeException e) {
            log.warn("Budget, échec : {}.", quoi, e);
            try {
                aPart.executeWithoutResult(t -> signaler.run());
            } catch (RuntimeException nonSignale) {
                log.error("Budget, échec non signalé : {}.", quoi, nonSignale);
            }
        }
    }
}
