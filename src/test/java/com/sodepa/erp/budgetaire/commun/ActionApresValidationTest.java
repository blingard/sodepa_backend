package com.sodepa.erp.budgetaire.commun;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/** Budget indisponible : l'opération d'origine aboutit et l'échec se signale (RG-BUD-039). */
class ActionApresValidationTest {

    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final ActionApresValidation action = new ActionApresValidation(transactions);

    @Test
    @DisplayName("Un échec ne remonte pas ; il se signale dans une autre transaction, elle aussi sans risque")
    void echecSignale() {
        AtomicInteger signalements = new AtomicInteger();
        Runnable enEchec = () -> {
            throw new IllegalStateException("budget indisponible");
        };

        assertThatCode(() -> action.executer("essai", enEchec, signalements::incrementAndGet)).doesNotThrowAnyException();
        assertThatCode(() -> action.executer("essai", enEchec, enEchec)).doesNotThrowAnyException();
        action.executer("essai", () -> { }, signalements::incrementAndGet);

        assertThat(signalements).hasValue(1);
        verify(transactions, times(3)).rollback(any());
        verify(transactions, times(2)).commit(any());
    }
}
