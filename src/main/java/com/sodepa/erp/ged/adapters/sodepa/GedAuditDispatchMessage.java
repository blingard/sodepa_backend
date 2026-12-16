package com.sodepa.erp.ged.adapters.sodepa;

import java.util.UUID;

/**
 * Charge utile RabbitMQ référençant une entrée {@code ged_audit_outbox} à répliquer vers ClickHouse.
 */
public record GedAuditDispatchMessage(
        UUID outboxId,
        String eventType
) {
}
