package com.sodepa.erp.audit.infrastructure.listener;

import com.sodepa.erp.audit.application.inputs.MakerCheckerMessageInput;
import com.sodepa.erp.audit.application.inputs.WorkflowEventMessageInput;
import com.sodepa.erp.audit.application.usecase.AuditEventPublisher.TransactionMessage;
import com.sodepa.erp.audit.infrastructure.repo.DuckDbAuditManager;
import com.sodepa.erp.audit.infrastructure.repo.JournalClickHouse;
import com.sodepa.erp.audit.infrastructure.repo.JournalClickHouse.Trace;
import com.sodepa.erp.audit.infrastructure.repo.TableJournal;
import com.sodepa.erp.configuration.RabbitMqConfig;
import com.sodepa.erp.configuration.RequestTrackingEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.ImmediateRequeueAmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.retry.MessageRecoverer;
import org.springframework.amqp.support.converter.SmartMessageConverter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;

import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Porte les traces d'audit de RabbitMQ à ClickHouse, par lots (#284).
 *
 * <p>Tant que ClickHouse ne peut pas écrire, le lot retourne dans sa file après une pause : les traces attendent
 * dans RabbitMQ, dont les files sont durables, au lieu de finir dans la file des échecs. Seule une trace que
 * ClickHouse refuse vraiment, ou un message illisible, y est mis de côté ; {@link RejeuAuditEnEchec} les représente.</p>
 */
@Component
@Slf4j
public class AuditRabbitListener {

    private final JournalClickHouse journal;
    private final SmartMessageConverter convertisseur;
    private final MessageRecoverer fileDesEchecs;
    private final ObjectProvider<DuckDbAuditManager> duckDb;
    private final Duration pause;
    /** Files en attente de ClickHouse : l'arrêt et la reprise se journalisent une fois, pas à chaque essai. */
    private final Set<String> enAttente = ConcurrentHashMap.newKeySet();

    public AuditRabbitListener(JournalClickHouse journal, SmartMessageConverter convertisseur, MessageRecoverer fileDesEchecs,
                               ObjectProvider<DuckDbAuditManager> duckDb,
                               @Value("${audit.clickhouse.pause:5s}") Duration pause) {
        this.journal = journal;
        this.convertisseur = convertisseur;
        this.fileDesEchecs = fileDesEchecs;
        this.duckDb = duckDb;
        this.pause = pause;
    }

    /** Lignes d'écritures comptables validées. */
    @RabbitListener(queues = RabbitMqConfig.TRANSACTIONS_QUEUE, containerFactory = RabbitMqConfig.FABRIQUE_AUDIT)
    public void consommerTransactions(List<Message> messages) {
        ecrire(TableJournal.TRANSACTIONS, new ParameterizedTypeReference<TransactionMessage>() { }, messages);
    }

    /** Appels des utilisateurs, gardés aussi dans le journal local DuckDB. */
    @RabbitListener(queues = RabbitMqConfig.ACTIVITIES_QUEUE, containerFactory = RabbitMqConfig.FABRIQUE_AUDIT)
    public void consommerActivites(List<Message> messages) {
        ecrire(TableJournal.ACTIVITES, new ParameterizedTypeReference<RequestTrackingEvent>() { }, messages);
    }

    /** Demandes et décisions maker-checker. */
    @RabbitListener(queues = RabbitMqConfig.MAKER_CHECKER_QUEUE, containerFactory = RabbitMqConfig.FABRIQUE_AUDIT)
    public void consommerDecisions(List<Message> messages) {
        ecrire(TableJournal.DECISIONS, new ParameterizedTypeReference<MakerCheckerMessageInput>() { }, messages);
    }

    /** Événements des circuits de validation. */
    @RabbitListener(queues = RabbitMqConfig.WORKFLOW_QUEUE, containerFactory = RabbitMqConfig.FABRIQUE_AUDIT)
    public void consommerCircuits(List<Message> messages) {
        ecrire(TableJournal.CIRCUITS, new ParameterizedTypeReference<WorkflowEventMessageInput>() { }, messages);
    }

    private <T> void ecrire(TableJournal<T> table, ParameterizedTypeReference<T> type, List<Message> messages) {
        List<Trace<T>> traces = new ArrayList<>(messages.size());
        Map<Trace<T>, Message> origine = new IdentityHashMap<>();
        Map<Message, RuntimeException> illisibles = new LinkedHashMap<>();
        boolean dejaTente = false;
        for (Message message : messages) {
            try {
                @SuppressWarnings("unchecked")
                T contenu = (T) convertisseur.fromMessage(message, type);
                Trace<T> trace = new Trace<>(identifiant(message, contenu), contenu);
                traces.add(trace);
                origine.put(trace, message);
                dejaTente |= Boolean.TRUE.equals(message.getMessageProperties().getRedelivered())
                        || message.getMessageProperties().getHeader(RejeuAuditEnEchec.REJEUX) != null;
            } catch (RuntimeException e) {
                illisibles.put(message, e);
            }
        }
        if (table == TableJournal.ACTIVITES) {
            enregistrerLocalement(traces);
        }
        try {
            List<Trace<T>> refusees = journal.ecrire(table, traces, dejaTente);
            // Mis de côté une fois le reste écrit : un lot remis en file les y porterait à chaque nouvel essai.
            illisibles.forEach(fileDesEchecs::recover);
            for (Trace<T> refusee : refusees) {
                fileDesEchecs.recover(origine.get(refusee), new IllegalStateException("Trace refusée par ClickHouse"));
            }
            if (enAttente.remove(table.nom())) {
                log.info("[AUDIT] ClickHouse répond de nouveau : reprise de {}.", table.nom());
            }
        } catch (SQLException e) {
            if (enAttente.add(table.nom())) {
                log.warn("[AUDIT] ClickHouse n'écrit pas ({}) : les traces attendent dans RabbitMQ. {}", table.nom(), e.getMessage());
            }
            patienter();
            throw new ImmediateRequeueAmqpException("ClickHouse n'écrit pas, lot remis en file", e);
        }
    }

    /**
     * Identifiant de la trace : le sien, sinon celui du message. Un message d'avant #284 n'en a pas : son contenu
     * en donne un, toujours le même.
     */
    private static UUID identifiant(Message message, Object contenu) {
        UUID propre = switch (contenu) {
            case TransactionMessage t -> t.getId();
            case MakerCheckerMessageInput d -> d.id();
            case WorkflowEventMessageInput w -> w.id();
            default -> null;
        };
        if (propre != null) {
            return propre;
        }
        try {
            return UUID.fromString(message.getMessageProperties().getMessageId());
        } catch (IllegalArgumentException | NullPointerException e) {
            return UUID.nameUUIDFromBytes(message.getBody());
        }
    }

    @SuppressWarnings("unchecked")
    private <T> void enregistrerLocalement(List<Trace<T>> traces) {
        duckDb.ifAvailable(d -> d.saveUserActivities((List<Trace<RequestTrackingEvent>>) (List<?>) traces));
    }

    private void patienter() {
        try {
            Thread.sleep(pause);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
