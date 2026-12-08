package com.sodepa.erp.ged.adapters.sodepa;

import com.sodepa.erp.configuration.RabbitMqConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Consommateur RabbitMQ répliquant les événements Outbox GED/GEC vers ClickHouse.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "ged.analytics", name = "provider", havingValue = "clickhouse", matchIfMissing = true)
public class GedAuditRabbitListener {

    private final ClickHouseGedAnalyticsAdapter analyticsAdapter;

    @RabbitListener(queues = RabbitMqConfig.GED_AUDIT_QUEUE)
    public void consumeGedAudit(GedAuditDispatchMessage message) {
        if (message == null || message.outboxId() == null) {
            return;
        }
        analyticsAdapter.replayOutboxEntry(message.outboxId());
    }
}
