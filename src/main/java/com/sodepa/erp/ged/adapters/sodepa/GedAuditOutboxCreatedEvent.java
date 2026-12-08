package com.sodepa.erp.ged.adapters.sodepa;

import java.util.UUID;

/**
 * Événement applicatif Spring émis lors de l'enregistrement d'une entrée Outbox GED.
 */
public record GedAuditOutboxCreatedEvent(
        UUID outboxId,
        String eventType
) {
}
