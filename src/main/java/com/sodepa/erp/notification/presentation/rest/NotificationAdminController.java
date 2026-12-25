package com.sodepa.erp.notification.presentation.rest;

import com.sodepa.erp.notification.application.NotificationAdministrationService;
import com.sodepa.erp.notification.application.template.RenderedNotificationContent;
import com.sodepa.erp.notification.infrastructure.entities.NotificationEntity;
import com.sodepa.erp.notification.infrastructure.entities.NotificationOutboxEntity;
import com.sodepa.erp.notification.infrastructure.entities.NotificationRuleEntity;
import com.sodepa.erp.notification.infrastructure.entities.NotificationTemplateEntity;
import com.sodepa.erp.notification.presentation.dto.PreviewNotificationTemplateRequest;
import com.sodepa.erp.notification.presentation.dto.UpsertNotificationRuleRequest;
import com.sodepa.erp.notification.presentation.dto.UpsertNotificationTemplateRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Administration des notifications : règles de routage événement × canal,
 * modèles HTML sûrs, supervision de l'Outbox et des notifications d'un tiers.
 *
 * <p>Aucune logique ici : chaque route délègue à
 * {@link NotificationAdministrationService}, qui contrôle la même permission
 * qu'elle (paramétrage : {@code CONFIGURE_NOTIFICATIONS}, supervision :
 * {@code SUPERVISE_NOTIFICATIONS}).</p>
 */
@RestController
@RequestMapping({"/api/admin/notifications", "/api/v1/admin/notifications"})
@RequiredArgsConstructor
@Tag(name = "Administration Notifications", description = "Gestion des règles événement × canal, modèles HTML sécurisés et supervision Outbox/DLQ")
public class NotificationAdminController {

    private final NotificationAdministrationService administration;

    @GetMapping("/rules")
    @PreAuthorize("hasAuthority('CONFIGURE_NOTIFICATIONS')")
    @Operation(summary = "Lister toutes les règles de notification événement × canal")
    public ResponseEntity<List<NotificationRuleEntity>> listRules() {
        return ResponseEntity.ok(administration.listerRegles());
    }

    @GetMapping("/rules/{typeEvenement}")
    @PreAuthorize("hasAuthority('CONFIGURE_NOTIFICATIONS')")
    @Operation(summary = "Lister les règles associées à un type d'événement")
    public ResponseEntity<List<NotificationRuleEntity>> getRulesForEvent(@PathVariable String typeEvenement) {
        return ResponseEntity.ok(administration.reglesDeLEvenement(typeEvenement));
    }

    @PostMapping("/rules/verifier-creation")
    @PreAuthorize("hasAuthority('CONFIGURE_NOTIFICATIONS')")
    @Operation(summary = "Vérifier l'enregistrement d'une règle, sans rien écrire")
    public com.sodepa.erp.share.doublons.VerificationCreation verifierRegle(@RequestBody UpsertNotificationRuleRequest request) {
        return administration.verifierRegle(request);
    }

    @PutMapping("/rules")
    @PreAuthorize("hasAuthority('CONFIGURE_NOTIFICATIONS')")
    @Operation(summary = "Créer ou mettre à jour une règle événement × canal (règles critiques non désactivables)")
    public ResponseEntity<NotificationRuleEntity> upsertRule(@Valid @RequestBody UpsertNotificationRuleRequest request) {
        return ResponseEntity.ok(administration.enregistrerRegle(request));
    }

    @GetMapping("/templates")
    @PreAuthorize("hasAuthority('CONFIGURE_NOTIFICATIONS')")
    @Operation(summary = "Lister les modèles de notification enregistrés en base")
    public ResponseEntity<List<NotificationTemplateEntity>> listTemplates() {
        return ResponseEntity.ok(administration.listerModeles());
    }

    @PostMapping("/templates/verifier-creation")
    @PreAuthorize("hasAuthority('CONFIGURE_NOTIFICATIONS')")
    @Operation(summary = "Vérifier l'enregistrement d'un modèle, sans rien écrire")
    public com.sodepa.erp.share.doublons.VerificationCreation verifierModele(@RequestBody UpsertNotificationTemplateRequest request) {
        return administration.verifierModele(request);
    }

    @PutMapping("/templates")
    @PreAuthorize("hasAuthority('CONFIGURE_NOTIFICATIONS')")
    @Operation(summary = "Créer ou mettre à jour un modèle HTML/texte sécurisé (validation Anti-SSTI / Anti-XSS)")
    public ResponseEntity<NotificationTemplateEntity> upsertTemplate(
            @Valid @RequestBody UpsertNotificationTemplateRequest request) {
        return ResponseEntity.ok(administration.enregistrerModele(request));
    }

    @PostMapping("/templates/preview")
    @PreAuthorize("hasAuthority('CONFIGURE_NOTIFICATIONS')")
    @Operation(summary = "Prévisualiser le rendu sécurisé d'un modèle avec variables de test")
    public ResponseEntity<RenderedNotificationContent> previewTemplate(
            @Valid @RequestBody PreviewNotificationTemplateRequest request) {
        return ResponseEntity.ok(administration.previsualiserModele(request));
    }

    @GetMapping("/outbox/stats")
    @PreAuthorize("hasAuthority('SUPERVISE_NOTIFICATIONS')")
    @Operation(summary = "Consulter les compteurs par statut de l'Outbox des notifications")
    public ResponseEntity<Map<String, Long>> outboxStats() {
        return ResponseEntity.ok(administration.statistiquesOutbox());
    }

    @PostMapping("/outbox/{outboxId}/retry")
    @PreAuthorize("hasAuthority('SUPERVISE_NOTIFICATIONS')")
    @Operation(summary = "Réinjecter manuellement une entrée Outbox échouée ou en DLQ")
    public ResponseEntity<NotificationOutboxEntity> retryOutbox(@PathVariable UUID outboxId) {
        return ResponseEntity.ok(administration.reinjecterOutbox(outboxId));
    }

    /** Notifications reçues par un autre utilisateur, pour l'assistance. */
    @GetMapping("/utilisateurs/{utilisateurId}")
    @PreAuthorize("hasAuthority('SUPERVISE_NOTIFICATIONS')")
    @Operation(summary = "Lister de façon paginée les notifications reçues par un utilisateur donné")
    public ResponseEntity<Page<NotificationEntity>> notificationsDe(
            @PathVariable UUID utilisateurId,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(administration.notificationsDe(utilisateurId, pageable));
    }
}
