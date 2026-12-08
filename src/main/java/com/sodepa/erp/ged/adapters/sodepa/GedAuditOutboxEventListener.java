package com.sodepa.erp.ged.adapters.sodepa;

import com.sodepa.erp.configuration.RabbitMqConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Publie vers RabbitMQ les entrées Outbox GED uniquement après commit PostgreSQL réussi ({@code AFTER_COMMIT}).
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "ged.analytics", name = "provider", havingValue = "clickhouse", matchIfMissing = true)
public class GedAuditOutboxEventListener {

    private final RabbitTemplate rabbitTemplate;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onOutboxCreated(GedAuditOutboxCreatedEvent event) {
        if (event == null || event.outboxId() == null) {
            return;
        }
        try {
            rabbitTemplate.convertAndSend(
                    RabbitMqConfig.AUDIT_EXCHANGE,
                    RabbitMqConfig.ROUTING_GED_AUDIT,
                    new GedAuditDispatchMessage(event.outboxId(), event.eventType())
            );
        } catch (AmqpException ex) {
            log.warn("[GED-OUTBOX] RabbitMQ indisponible — l'entrée {} sera rejouée par le planificateur : {}",
                    event.outboxId(), ex.getMessage());
        }
    }
}
