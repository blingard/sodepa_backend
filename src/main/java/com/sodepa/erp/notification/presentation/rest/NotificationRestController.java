package com.sodepa.erp.notification.presentation.rest;

import com.sodepa.erp.notification.application.NotificationAdministrationService;
import com.sodepa.erp.notification.application.NotificationAdministrationService.EnvoiDirect;
import com.sodepa.erp.notification.application.NotificationService;
import com.sodepa.erp.notification.application.governance.NotificationPreferenceService;
import com.sodepa.erp.notification.infrastructure.entities.NotificationEntity;
import com.sodepa.erp.notification.infrastructure.entities.NotificationUserPreferenceEntity;
import com.sodepa.erp.notification.presentation.dto.DispatchNotificationRequest;
import com.sodepa.erp.notification.presentation.dto.UpdateNotificationPreferencesRequest;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Notifications de la personne connectée (lecture, acquittement, préférences)
 * et émission d'un message à la main.
 *
 * <p>Les routes personnelles n'ont pas de permission : l'utilisateur visé est
 * toujours celui du jeton, jamais un paramètre. Les notifications d'un autre
 * utilisateur se lisent sur l'administration
 * ({@code /api/admin/notifications/utilisateurs/{id}}). Les émissions exigent
 * {@code SEND_NOTIFICATIONS}, contrôlée aussi par
 * {@link NotificationAdministrationService}.</p>
 */
@RestController
@RequestMapping({"/api/notifications", "/api/v1/notifications"})
@RequiredArgsConstructor
@Tag(name = "Notifications (Multi-Canal)", description = "API d'envoi, consultation et gestion des préférences de notifications ERP SODEPA")
public class NotificationRestController {

    private final NotificationService notificationService;
    private final NotificationPreferenceService preferenceService;
    private final NotificationAdministrationService administration;
    private final UtilsService utilsService;

    @GetMapping
    @Operation(summary = "Lister mes notifications (Email, SMS, WhatsApp, In-App)")
    public ResponseEntity<List<NotificationEntity>> listerNotifications() {
        return ResponseEntity.ok(notificationService.listerNotificationsUtilisateur(utilisateurConnecte()));
    }

    @GetMapping("/page")
    @Operation(summary = "Lister de façon paginée mes notifications")
    public ResponseEntity<Page<NotificationEntity>> listerNotificationsPaginees(
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(notificationService.listerNotificationsUtilisateur(utilisateurConnecte(), pageable));
    }

    @GetMapping("/en-attente")
    @Operation(summary = "Lister les notifications In-App non lues (cloche UI) de l'utilisateur connecté")
    public ResponseEntity<List<NotificationEntity>> listerNotificationsEnAttente() {
        return ResponseEntity.ok(notificationService.listerNotificationsEnAttenteUtilisateur(utilisateurConnecte()));
    }

    /** Seul le destinataire acquitte une notification : le service refuse celle d'un autre. */
    @PatchMapping("/{id}/lue")
    @Operation(summary = "Marquer une de mes notifications comme lue")
    public ResponseEntity<NotificationEntity> marquerCommeLue(@PathVariable UUID id) {
        return ResponseEntity.ok(notificationService.marquerCommeLue(id, utilisateurConnecte(), false));
    }

    @GetMapping("/preferences")
    @Operation(summary = "Consulter mes préférences de réception des notifications")
    public ResponseEntity<NotificationUserPreferenceEntity> getMyPreferences() {
        return ResponseEntity.ok(preferenceService.getPreferences(utilisateurConnecte()));
    }

    @PutMapping("/preferences")
    @Operation(summary = "Mettre à jour mes préférences de réception des notifications")
    public ResponseEntity<NotificationUserPreferenceEntity> updateMyPreferences(
            @Valid @RequestBody UpdateNotificationPreferencesRequest request) {
        return ResponseEntity.ok(preferenceService.updatePreferences(utilisateurConnecte(), request));
    }

    @PostMapping("/email")
    @PreAuthorize("hasAuthority('SEND_NOTIFICATIONS')")
    @Operation(summary = "Envoyer une notification par Email")
    public ResponseEntity<NotificationEntity> envoyerEmail(
            @RequestParam(required = false) UUID utilisateurId,
            @RequestParam String destinataireNom,
            @RequestParam String email,
            @RequestParam String sujet,
            @RequestParam String messageCorps,
            @RequestParam(defaultValue = "NOTIFICATION_EMAIL") String typeEvenement,
            @RequestParam(required = false) String referenceEntiteType,
            @RequestParam(required = false) String referenceEntiteId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(administration.envoyerEmail(new EnvoiDirect(
                utilisateurId, destinataireNom, email, sujet, messageCorps,
                typeEvenement, referenceEntiteType, referenceEntiteId)));
    }

    @PostMapping("/sms")
    @PreAuthorize("hasAuthority('SEND_NOTIFICATIONS')")
    @Operation(summary = "Envoyer une notification par SMS")
    public ResponseEntity<NotificationEntity> envoyerSms(
            @RequestParam(required = false) UUID utilisateurId,
            @RequestParam String destinataireNom,
            @RequestParam String telephoneSms,
            @RequestParam(defaultValue = "Alerte SMS SODEPA") String sujet,
            @RequestParam String messageCorps,
            @RequestParam(defaultValue = "NOTIFICATION_SMS") String typeEvenement,
            @RequestParam(required = false) String referenceEntiteType,
            @RequestParam(required = false) String referenceEntiteId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(administration.envoyerSms(new EnvoiDirect(
                utilisateurId, destinataireNom, telephoneSms, sujet, messageCorps,
                typeEvenement, referenceEntiteType, referenceEntiteId)));
    }

    @PostMapping("/whatsapp")
    @PreAuthorize("hasAuthority('SEND_NOTIFICATIONS')")
    @Operation(summary = "Envoyer une notification par WhatsApp Business")
    public ResponseEntity<NotificationEntity> envoyerWhatsApp(
            @RequestParam(required = false) UUID utilisateurId,
            @RequestParam String destinataireNom,
            @RequestParam String telephoneWhatsapp,
            @RequestParam(defaultValue = "Alerte WhatsApp SODEPA") String sujet,
            @RequestParam String messageCorps,
            @RequestParam(defaultValue = "NOTIFICATION_WHATSAPP") String typeEvenement,
            @RequestParam(required = false) String referenceEntiteType,
            @RequestParam(required = false) String referenceEntiteId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(administration.envoyerWhatsApp(new EnvoiDirect(
                utilisateurId, destinataireNom, telephoneWhatsapp, sujet, messageCorps,
                typeEvenement, referenceEntiteType, referenceEntiteId)));
    }

    @PostMapping("/dispatch")
    @PreAuthorize("hasAuthority('SEND_NOTIFICATIONS')")
    @Operation(summary = "Émettre une notification multi-canal gouvernée par règles et templates")
    public ResponseEntity<List<NotificationEntity>> dispatchMultiChannel(
            @Valid @RequestBody DispatchNotificationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(administration.emettre(request));
    }

    /** Identifiant de la personne connectée, tiré du jeton ; refus s'il est absent ou illisible. */
    private UUID utilisateurConnecte() {
        UserData userData = utilsService.getCurrentUserData();
        String brut = userData != null ? userData.userId() : null;
        try {
            return UUID.fromString(brut == null ? "" : brut.trim());
        } catch (IllegalArgumentException e) {
            throw new AccesRefuseException("Utilisateur non authentifié.");
        }
    }
}
