package com.sodepa.erp.ged.adapters.sodepa;

import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.spi.GedNotificationPort;
import com.sodepa.erp.notification.application.NotificationService;
import com.sodepa.erp.notification.infrastructure.entities.CanalNotification;
import com.sodepa.erp.notification.presentation.dto.DispatchNotificationRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Adaptateur SODEPA relayant les notifications GED / Service Courrier vers le moteur multi-canal.
 */
@Component
@RequiredArgsConstructor
public class SodepaGedNotificationAdapter implements GedNotificationPort {

    private final NotificationService notificationService;

    @Override
    public void notify(GedNotificationCommand command) {
        if (command == null) {
            throw new GedValidationException("Commande de notification GED manquante.");
        }
        if (command.body() == null || command.body().isBlank()) {
            throw new GedValidationException("Le corps de la notification GED est obligatoire.");
        }
        UUID recipientId = parseOptionalUuid(command.recipientUserId());
        String displayName = (command.recipientDisplayName() != null && !command.recipientDisplayName().isBlank())
                ? command.recipientDisplayName().trim()
                : "Collaborateur SODEPA";

        List<CanalNotification> canaux = new ArrayList<>();
        if (command.channels() == null || command.channels().isEmpty()) {
            canaux.add(CanalNotification.IN_APP);
            canaux.add(CanalNotification.EMAIL);
        } else {
            for (String rawChannel : command.channels()) {
                if (rawChannel == null || rawChannel.isBlank()) {
                    continue;
                }
                try {
                    canaux.add(CanalNotification.valueOf(rawChannel.trim().toUpperCase(Locale.ROOT)));
                } catch (IllegalArgumentException ex) {
                    throw new GedValidationException("Canal de notification invalide : " + rawChannel, ex);
                }
            }
            if (canaux.isEmpty()) {
                canaux.add(CanalNotification.IN_APP);
            }
        }

        DispatchNotificationRequest request = new DispatchNotificationRequest(
                recipientId,
                displayName,
                command.recipientEmail(),
                command.recipientPhone(),
                null,
                command.subject(),
                command.body(),
                command.eventType(),
                command.entityType(),
                command.entityId(),
                canaux,
                command.templateVariables(),
                command.idempotencyKey()
        );
        notificationService.dispatchMultiChannel(request);
    }

    private static UUID parseOptionalUuid(String rawUuid) {
        if (rawUuid == null || rawUuid.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(rawUuid.trim());
        } catch (IllegalArgumentException ex) {
            throw new GedValidationException("Identifiant utilisateur destinataire invalide : " + rawUuid, ex);
        }
    }
}
