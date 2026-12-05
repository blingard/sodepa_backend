package com.sodepa.erp.notification;

import com.sodepa.erp.notification.application.NotificationAdministrationService;
import com.sodepa.erp.notification.application.NotificationAdministrationService.EnvoiDirect;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.sodepa.erp.utils.Permissions.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

/**
 * Notifications (lot 3) : l'administration s'ouvrait avec « paramétrage ou
 * supervision du workflow, ou validation de notification », et l'émission à
 * quiconque passait un test écrit à la main (dont une exception pour
 * {@code admin_maker}). Chaque méthode exige désormais la permission de sa
 * route.
 * <p>
 * Les dépendances autres que {@link UtilsService} sont laissées à
 * {@code null} : un refus obtenu prouve que le contrôle passe avant tout accès
 * aux données ou tout envoi.
 * </p>
 */
@ExtendWith(MockitoExtension.class)
class NotificationAdministrationPermissionsTest {

    @Mock
    private UtilsService utilsService;

    @InjectMocks
    private NotificationAdministrationService administration;

    @Test
    @DisplayName("sans la permission de la route, chaque méthode refuse avant de toucher aux données")
    void chaqueMethodeRefuseSansSaPermission() {
        UUID id = UUID.randomUUID();
        EnvoiDirect envoi = new EnvoiDirect(id, "Paul", "paul@sodepa.cm", "Sujet", "Corps", null, null, null);
        Map<String, Cas> cas = new LinkedHashMap<>();
        cas.put("règles", new Cas(() -> administration.listerRegles(), CONFIGURE_NOTIFICATIONS));
        cas.put("règles d'un événement", new Cas(() -> administration.reglesDeLEvenement("WORKFLOW_REJET_DOSSIER"), CONFIGURE_NOTIFICATIONS));
        cas.put("règle", new Cas(() -> administration.enregistrerRegle(null), CONFIGURE_NOTIFICATIONS));
        cas.put("modèles", new Cas(() -> administration.listerModeles(), CONFIGURE_NOTIFICATIONS));
        cas.put("modèle", new Cas(() -> administration.enregistrerModele(null), CONFIGURE_NOTIFICATIONS));
        cas.put("prévisualisation", new Cas(() -> administration.previsualiserModele(null), CONFIGURE_NOTIFICATIONS));
        cas.put("compteurs de l'Outbox", new Cas(() -> administration.statistiquesOutbox(), SUPERVISE_NOTIFICATIONS));
        cas.put("réinjection", new Cas(() -> administration.reinjecterOutbox(id), SUPERVISE_NOTIFICATIONS));
        cas.put("notifications d'un tiers", new Cas(() -> administration.notificationsDe(id, PageRequest.of(0, 20)), SUPERVISE_NOTIFICATIONS));
        cas.put("email", new Cas(() -> administration.envoyerEmail(envoi), SEND_NOTIFICATIONS));
        cas.put("SMS", new Cas(() -> administration.envoyerSms(envoi), SEND_NOTIFICATIONS));
        cas.put("WhatsApp", new Cas(() -> administration.envoyerWhatsApp(envoi), SEND_NOTIFICATIONS));
        cas.put("multi-canal", new Cas(() -> administration.emettre(null), SEND_NOTIFICATIONS));

        doThrow(new AccesRefuseException("refus")).when(utilsService).hasPermission(any());
        List<String> ecarts = new ArrayList<>();
        cas.forEach((nom, c) -> {
            clearInvocations(utilsService);
            Throwable refus = assertThrows(Throwable.class, c.appel(), nom);
            if (!(refus instanceof AccesRefuseException)) {
                ecarts.add(nom + " : " + refus.getClass().getSimpleName() + " au lieu d'un refus");
                return;
            }
            verify(utilsService).hasPermission(c.permission());
        });
        assertEquals(List.of(), ecarts);
    }

    private record Cas(Executable appel, Permissions permission) {
    }
}
