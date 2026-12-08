package com.sodepa.erp.ged.core.spi;

import java.util.Map;
import java.util.Set;

/**
 * Port SPI d'envoi de notifications métier GED / Service Courrier.
 */
public interface GedNotificationPort {

    void notify(GedNotificationCommand command);

    record GedNotificationCommand(
            String recipientUserId,
            String recipientDisplayName,
            String recipientEmail,
            String recipientPhone,
            String subject,
            String body,
            String eventType,
            String entityType,
            String entityId,
            Set<String> channels,
            Map<String, String> templateVariables,
            String idempotencyKey
    ) {
    }
}
