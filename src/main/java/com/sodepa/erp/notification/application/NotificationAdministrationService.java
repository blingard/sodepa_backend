package com.sodepa.erp.notification.application;

import com.sodepa.erp.notification.application.governance.NotificationRuleService;
import com.sodepa.erp.notification.application.template.NotificationTemplateService;
import com.sodepa.erp.notification.application.template.RenderedNotificationContent;
import com.sodepa.erp.notification.infrastructure.entities.NotificationEntity;
import com.sodepa.erp.notification.infrastructure.entities.NotificationOutboxEntity;
import com.sodepa.erp.notification.infrastructure.entities.NotificationRuleEntity;
import com.sodepa.erp.notification.infrastructure.entities.NotificationTemplateEntity;
import com.sodepa.erp.notification.infrastructure.entities.OutboxStatus;
import com.sodepa.erp.notification.infrastructure.outbox.NotificationOutboxService;
import com.sodepa.erp.notification.infrastructure.repo.NotificationOutboxRepository;
import com.sodepa.erp.notification.infrastructure.repo.NotificationRepository;
import com.sodepa.erp.notification.presentation.dto.DispatchNotificationRequest;
import com.sodepa.erp.notification.presentation.dto.PreviewNotificationTemplateRequest;
import com.sodepa.erp.notification.presentation.dto.UpsertNotificationRuleRequest;
import com.sodepa.erp.notification.presentation.dto.UpsertNotificationTemplateRequest;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Ce que les routes de notifications font au-delà des données de la personne
 * connectée : paramétrer (règles événement × canal, modèles), superviser
 * (Outbox, notifications d'un tiers) et émettre un message à la main.
 * <p>
 * Chaque méthode contrôle d'abord la permission de sa route. Les services
 * sous-jacents ({@link NotificationService}, règles, modèles, Outbox) restent
 * sans contrôle : les autres modules s'en servent pour notifier au fil de leurs
 * événements, au nom du système et non d'un utilisateur habilité.
 * </p>
 */
@Service
@RequiredArgsConstructor
public class NotificationAdministrationService {

    private final NotificationService notificationService;
    private final NotificationRuleService ruleService;
    private final NotificationTemplateService templateService;
    private final NotificationOutboxRepository outboxRepository;
    private final NotificationOutboxService outboxService;
    private final NotificationRepository notificationRepository;
    private final UtilsService utilsService;

    /**
     * Message émis à la main sur un seul canal.
     *
     * @param coordonnee adresse électronique ou numéro de téléphone, selon le canal
     */
    public record EnvoiDirect(UUID utilisateurId, String destinataireNom, String coordonnee, String sujet,
                              String messageCorps, String typeEvenement, String referenceEntiteType,
                              String referenceEntiteId) {
    }

    // --- Paramétrage : règles et modèles ---

    /** Contrôle unique des créations, pour les routes de vérification. */
    @org.springframework.beans.factory.annotation.Autowired
    @org.springframework.context.annotation.Lazy
    private com.sodepa.erp.workflow.application.creation.CreationsSousCircuit creations;

    /** Contrôle l'enregistrement d'une règle sans rien écrire ; la clé ne vaut que pour une création. */
    public com.sodepa.erp.share.doublons.VerificationCreation verifierRegle(UpsertNotificationRuleRequest request) {
        utilsService.hasPermission(Permissions.CONFIGURE_NOTIFICATIONS);
        return creations.verifier(com.sodepa.erp.notification.infrastructure.regles.ReglesCreationNotification.REGLE, request);
    }

    /** Contrôle l'enregistrement d'un modèle sans rien écrire ; la clé ne vaut que pour une création. */
    public com.sodepa.erp.share.doublons.VerificationCreation verifierModele(UpsertNotificationTemplateRequest request) {
        utilsService.hasPermission(Permissions.CONFIGURE_NOTIFICATIONS);
        return creations.verifier(com.sodepa.erp.notification.infrastructure.regles.ReglesCreationNotification.MODELE, request);
    }

    public List<NotificationRuleEntity> listerRegles() {
        utilsService.hasPermission(Permissions.CONFIGURE_NOTIFICATIONS);
        return ruleService.listAllRules();
    }

    public List<NotificationRuleEntity> reglesDeLEvenement(String typeEvenement) {
        utilsService.hasPermission(Permissions.CONFIGURE_NOTIFICATIONS);
        return ruleService.getRulesForEvent(typeEvenement);
    }

    /** Les règles critiques restent non désactivables : {@link NotificationRuleService} le refuse. */
    @com.sodepa.erp.workflow.application.operations.SousCircuit(operation = "NOTIF_REGLE",
            libelle = "Règle d'envoi des notifications",
            permission = Permissions.CONFIGURE_NOTIFICATIONS, decision = Permissions.CONFIGURE_NOTIFICATIONS,
            creation = com.sodepa.erp.notification.infrastructure.regles.ReglesCreationNotification.REGLE)
    public NotificationRuleEntity enregistrerRegle(UpsertNotificationRuleRequest request) {
        utilsService.hasPermission(Permissions.CONFIGURE_NOTIFICATIONS);
        return ruleService.upsertRule(request, acteur());
    }

    public List<NotificationTemplateEntity> listerModeles() {
        utilsService.hasPermission(Permissions.CONFIGURE_NOTIFICATIONS);
        return templateService.listAllTemplates();
    }

    /** Le contenu est contrôlé (anti-SSTI, anti-XSS) par {@link NotificationTemplateService}. */
    @com.sodepa.erp.workflow.application.operations.SousCircuit(operation = "NOTIF_MODELE",
            libelle = "Modèle de notification",
            permission = Permissions.CONFIGURE_NOTIFICATIONS, decision = Permissions.CONFIGURE_NOTIFICATIONS,
            creation = com.sodepa.erp.notification.infrastructure.regles.ReglesCreationNotification.MODELE)
    public NotificationTemplateEntity enregistrerModele(UpsertNotificationTemplateRequest request) {
        utilsService.hasPermission(Permissions.CONFIGURE_NOTIFICATIONS);
        return templateService.upsertTemplate(request, acteur());
    }

    public RenderedNotificationContent previsualiserModele(PreviewNotificationTemplateRequest request) {
        utilsService.hasPermission(Permissions.CONFIGURE_NOTIFICATIONS);
        return templateService.preview(request);
    }

    // --- Supervision : Outbox et notifications d'un tiers ---

    /** Nombre d'entrées de l'Outbox par statut, tous statuts présents (zéro compris). */
    public Map<String, Long> statistiquesOutbox() {
        utilsService.hasPermission(Permissions.SUPERVISE_NOTIFICATIONS);
        Map<String, Long> stats = new LinkedHashMap<>();
        for (OutboxStatus status : OutboxStatus.values()) {
            stats.put(status.name(), outboxRepository.countByStatusIn(List.of(status)));
        }
        return stats;
    }

    /**
     * Remet une entrée échouée ou en file morte dans le circuit : compteurs
     * remis à zéro sur l'entrée et sur sa notification, puis republication.
     */
    public NotificationOutboxEntity reinjecterOutbox(UUID outboxId) {
        utilsService.hasPermission(Permissions.SUPERVISE_NOTIFICATIONS);
        NotificationOutboxEntity entry = outboxRepository.findById(outboxId)
                .orElseThrow(() -> new RessourceIntrouvableException("Entrée Outbox introuvable : " + outboxId));
        entry.setStatus(OutboxStatus.PENDING);
        entry.setRetryCount(0);
        entry.setNextRetryAt(LocalDateTime.now());
        entry.setLastError(null);
        entry.setPublishedAt(null);
        entry.setProcessedAt(null);
        NotificationOutboxEntity saved = outboxRepository.save(entry);

        notificationRepository.findById(saved.getNotificationId()).ifPresent(notif -> {
            notif.setRetryCount(0);
            notif.setNextRetryAt(null);
            notif.setErreurTechnique(null);
            notificationRepository.save(notif);
        });
        outboxService.publishToBroker(saved.getId());
        return saved;
    }

    /**
     * Notifications reçues par un autre utilisateur (assistance). Les siennes,
     * chacun les lit sur {@code /api/notifications}, sans permission.
     */
    public Page<NotificationEntity> notificationsDe(UUID utilisateurId, Pageable pageable) {
        utilsService.hasPermission(Permissions.SUPERVISE_NOTIFICATIONS);
        return notificationService.listerNotificationsUtilisateur(utilisateurId, pageable);
    }

    // --- Émission à la main ---

    public NotificationEntity envoyerEmail(EnvoiDirect envoi) {
        utilsService.hasPermission(Permissions.SEND_NOTIFICATIONS);
        return notificationService.envoyerEmail(envoi.utilisateurId(), envoi.destinataireNom(), envoi.coordonnee(),
                envoi.sujet(), envoi.messageCorps(), envoi.typeEvenement(), envoi.referenceEntiteType(),
                envoi.referenceEntiteId());
    }

    public NotificationEntity envoyerSms(EnvoiDirect envoi) {
        utilsService.hasPermission(Permissions.SEND_NOTIFICATIONS);
        return notificationService.envoyerSms(envoi.utilisateurId(), envoi.destinataireNom(), envoi.coordonnee(),
                envoi.sujet(), envoi.messageCorps(), envoi.typeEvenement(), envoi.referenceEntiteType(),
                envoi.referenceEntiteId());
    }

    public NotificationEntity envoyerWhatsApp(EnvoiDirect envoi) {
        utilsService.hasPermission(Permissions.SEND_NOTIFICATIONS);
        return notificationService.envoyerWhatsApp(envoi.utilisateurId(), envoi.destinataireNom(), envoi.coordonnee(),
                envoi.sujet(), envoi.messageCorps(), envoi.typeEvenement(), envoi.referenceEntiteType(),
                envoi.referenceEntiteId());
    }

    /** Émission gouvernée par les règles et les modèles, sur les canaux demandés. */
    public List<NotificationEntity> emettre(DispatchNotificationRequest request) {
        utilsService.hasPermission(Permissions.SEND_NOTIFICATIONS);
        return notificationService.dispatchMultiChannel(request);
    }

    private String acteur() {
        return utilsService.getCurrentUserData().username();
    }
}
