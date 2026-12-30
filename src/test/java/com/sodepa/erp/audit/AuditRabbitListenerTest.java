package com.sodepa.erp.audit;

import com.sodepa.erp.audit.application.usecase.AuditEventPublisher.TransactionMessage;
import com.sodepa.erp.audit.infrastructure.listener.AuditRabbitListener;
import com.sodepa.erp.audit.infrastructure.repo.DuckDbAuditManager;
import com.sodepa.erp.audit.infrastructure.repo.JournalClickHouse;
import com.sodepa.erp.audit.infrastructure.repo.JournalClickHouse.Trace;
import com.sodepa.erp.audit.infrastructure.repo.TableJournal;
import com.sodepa.erp.configuration.RabbitMqConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.ImmediateRequeueAmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.retry.MessageRecoverer;
import org.springframework.amqp.support.converter.SmartMessageConverter;
import org.springframework.beans.factory.ObjectProvider;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("Consommateur d'audit : attendre ClickHouse, mettre de côté ce qu'il refuse")
class AuditRabbitListenerTest {

    private final SmartMessageConverter convertisseur = new RabbitMqConfig().messageConverter();
    private final JournalClickHouse journal = mock(JournalClickHouse.class);
    private final MessageRecoverer echecs = mock(MessageRecoverer.class);
    @SuppressWarnings("unchecked")
    private final ObjectProvider<DuckDbAuditManager> duckDb = mock(ObjectProvider.class);
    private AuditRabbitListener consommateur;

    private final Message lisible = message(new TransactionMessage(UUID.randomUUID(), "601000", BigDecimal.TEN,
            BigDecimal.ZERO, "Essai", LocalDate.of(2026, 12, 30), null));
    private final Message illisible = new Message("pas du json".getBytes(StandardCharsets.UTF_8), json());

    @BeforeEach
    void preparer() {
        consommateur = new AuditRabbitListener(journal, convertisseur, echecs, duckDb, Duration.ZERO);
    }

    @Test
    @DisplayName("ClickHouse muet : le lot retourne dans sa file, même son message illisible n'est pas mis de côté")
    void clickHouseMuet() throws SQLException {
        when(journal.ecrire(any(), any(), anyBoolean())).thenThrow(new SQLException("Connection refused"));

        assertThrows(ImmediateRequeueAmqpException.class,
                () -> consommateur.consommerTransactions(List.of(lisible, illisible)));

        verify(echecs, never()).recover(any(), any());
    }

    @Test
    @DisplayName("Message illisible : mis de côté, le reste du lot est écrit")
    void messageIllisible() throws SQLException {
        when(journal.ecrire(any(), any(), anyBoolean())).thenReturn(List.of());

        consommateur.consommerTransactions(List.of(illisible, lisible));

        verify(echecs).recover(eq(illisible), any());
        verify(echecs, never()).recover(eq(lisible), any());
        assertEquals(1, traces(false).size());
    }

    @Test
    @DisplayName("Trace refusée : son message d'origine part dans la file des échecs")
    void traceRefusee() throws SQLException {
        when(journal.ecrire(any(), any(), anyBoolean())).thenAnswer(i -> i.getArgument(1));

        consommateur.consommerTransactions(List.of(lisible));

        verify(echecs).recover(eq(lisible), any());
    }

    @Test
    @DisplayName("Lot représenté : le journal vérifie ce qu'il a déjà, avec le même identifiant")
    void lotRepresente() throws SQLException {
        when(journal.ecrire(any(), any(), anyBoolean())).thenReturn(List.of());
        consommateur.consommerTransactions(List.of(lisible));
        UUID premier = traces(false).getFirst().id();

        lisible.getMessageProperties().setRedelivered(true);
        consommateur.consommerTransactions(List.of(lisible));

        assertEquals(premier, traces(true).getFirst().id());
    }

    private List<Trace<TransactionMessage>> traces(boolean dejaTente) throws SQLException {
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Trace<TransactionMessage>>> lot = ArgumentCaptor.forClass(List.class);
        verify(journal).ecrire(eq(TableJournal.TRANSACTIONS), lot.capture(), eq(dejaTente));
        return lot.getValue();
    }

    private Message message(Object contenu) {
        return convertisseur.toMessage(contenu, new MessageProperties());
    }

    private static MessageProperties json() {
        MessageProperties proprietes = new MessageProperties();
        proprietes.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        return proprietes;
    }
}
