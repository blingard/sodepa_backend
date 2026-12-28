package com.sodepa.erp.budgetaire.depense.infrastructure.adapter;

import com.sodepa.erp.budgetaire.depense.application.MessageBudget;
import com.sodepa.erp.notification.application.NotificationService;
import com.sodepa.erp.notification.infrastructure.entities.CanalNotification;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Remet les messages du budget par les notifications de l'ERP.
 *
 * <p>
 * Après la validation de la transaction, dans la sienne : une notification qui
 * échoue est journalisée, elle ne défait pas la dépense.
 * </p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class EnvoiMessagesBudget {

    private final NotificationService notifications;
    private final UserRepository utilisateurs;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void remettre(MessageBudget message) {
        for (UtilisateurEntity compte : utilisateurs.findAllById(message.comptes())) {
            try {
                notifications.envoyerEmail(compte.getId(), nom(compte), compte.getEmail(), message.titre(),
                        message.message(), "BUDGET", CanalNotification.IN_APP);
            } catch (RuntimeException e) {
                log.warn("Budget : message « {} » non remis au compte {} : {}", message.titre(), compte.getId(),
                        e.getMessage());
            }
        }
    }

    private static String nom(UtilisateurEntity compte) {
        return Stream.of(compte.getPrenom(), compte.getNom()).filter(Objects::nonNull)
                .collect(Collectors.joining(" "));
    }
}
