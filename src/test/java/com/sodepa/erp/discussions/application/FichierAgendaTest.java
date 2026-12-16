package com.sodepa.erp.discussions.application;

import com.sodepa.erp.discussions.infrastructure.ReunionEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class FichierAgendaTest {

    private final ReunionEntity reunion = ReunionEntity.builder().discussionId(UUID.randomUUID())
            .organisateurId(UUID.randomUUID()).debut(Instant.parse("2026-12-17T09:00:00Z"))
            .fin(Instant.parse("2026-12-17T10:30:00Z")).version(2)
            .description("Points :\n1; 2, 3 \\ fin " + "é😀".repeat(60)).build();

    private String fichier(boolean maintenue) {
        return FichierAgenda.de(reunion, "Budget, suite", "Anne \"A\" Essai", "anne@it.sodepa.cm", "https://erp/r",
                maintenue);
    }

    @Test
    @DisplayName("horaires en temps universel, textes échappés, lignes d'au plus 75 octets")
    void contenu() {
        String f = fichier(true);
        assertTrue(f.startsWith("BEGIN:VCALENDAR\r\n") && f.endsWith("END:VCALENDAR\r\n"));
        for (String ligne : f.split("\r\n")) {
            assertTrue(ligne.getBytes(StandardCharsets.UTF_8).length <= 75, ligne);
            assertFalse(ligne.contains("\n"), ligne);
        }
        String deplie = f.replace("\r\n ", "");
        assertTrue(deplie.contains("METHOD:PUBLISH\r\n"));
        assertTrue(deplie.contains("UID:" + reunion.getDiscussionId() + "@erp.sodepa\r\nSEQUENCE:2\r\n"));
        assertTrue(deplie.contains("DTSTART:20261217T090000Z\r\nDTEND:20261217T103000Z\r\n"));
        assertTrue(deplie.contains("SUMMARY:Budget\\, suite\r\n"));
        assertTrue(deplie.contains("DESCRIPTION:Points :\\n1\\; 2\\, 3 \\\\ fin é😀é😀"), deplie);
        assertTrue(deplie.contains("ORGANIZER;CN=\"Anne A Essai\":mailto:anne@it.sodepa.cm\r\n"));
        assertTrue(deplie.contains("TRIGGER:-PT15M\r\n"));
    }

    @Test
    @DisplayName("annulée, la réunion quitte l'agenda, sans rappel")
    void annulation() {
        String f = fichier(false);
        assertTrue(f.contains("METHOD:CANCEL\r\n") && f.contains("STATUS:CANCELLED\r\n"));
        assertFalse(f.contains("VALARM"));
    }
}
