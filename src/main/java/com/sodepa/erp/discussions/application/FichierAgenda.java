package com.sodepa.erp.discussions.application;

import com.sodepa.erp.discussions.infrastructure.ReunionEntity;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * Une réunion au format iCalendar (RFC 5545), que les agendas savent lire.
 *
 * <p>Publiée, et non « à confirmer » : les réponses se donnent dans l'ERP, pas
 * par un e-mail de l'agenda, que personne ne lirait.</p>
 */
final class FichierAgenda {

    private static final DateTimeFormatter UTC =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);
    /** Une ligne compte au plus 75 octets ; la suite va à la ligne suivante, après une espace. */
    private static final int LIGNE_MAX = 75;

    private FichierAgenda() {
    }

    /** @param maintenue sinon, l'agenda retire la réunion */
    static String de(ReunionEntity reunion, String sujet, String organisateur, String email, String lien,
                     boolean maintenue) {
        StringBuilder f = new StringBuilder();
        ligne(f, "BEGIN:VCALENDAR");
        ligne(f, "VERSION:2.0");
        ligne(f, "PRODID:-//SODEPA//ERP//FR");
        ligne(f, "METHOD:" + (maintenue ? "PUBLISH" : "CANCEL"));
        ligne(f, "BEGIN:VEVENT");
        ligne(f, "UID:" + reunion.getDiscussionId() + "@erp.sodepa");
        ligne(f, "SEQUENCE:" + reunion.getVersion());
        ligne(f, "DTSTAMP:" + UTC.format(Instant.now()));
        ligne(f, "DTSTART:" + UTC.format(reunion.getDebut()));
        ligne(f, "DTEND:" + UTC.format(reunion.getFin()));
        ligne(f, "SUMMARY:" + texte(sujet));
        String description = reunion.getDescription() == null ? lien : reunion.getDescription() + "\n\n" + lien;
        ligne(f, "DESCRIPTION:" + texte(description));
        ligne(f, "LOCATION:" + "Visioconférence");
        ligne(f, "URL:" + lien);
        if (email != null && email.matches("[^\\s\\p{Cntrl}]+@[^\\s\\p{Cntrl}]+")) {
            ligne(f, "ORGANIZER;CN=\"" + organisateur.replaceAll("[\"\\p{Cntrl}]", "") + "\":mailto:" + email);
        }
        ligne(f, "STATUS:" + (maintenue ? "CONFIRMED" : "CANCELLED"));
        if (maintenue) {
            ligne(f, "BEGIN:VALARM");
            ligne(f, "ACTION:DISPLAY");
            ligne(f, "DESCRIPTION:" + texte(sujet));
            ligne(f, "TRIGGER:-PT" + MesReunions.RAPPEL.toMinutes() + "M");
            ligne(f, "END:VALARM");
        }
        ligne(f, "END:VEVENT");
        ligne(f, "END:VCALENDAR");
        return f.toString();
    }

    private static String texte(String valeur) {
        return valeur.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,")
                .replaceAll("\\R", "\\\\n").replaceAll("\\p{Cntrl}", "");
    }

    /** Coupe entre deux caractères, jamais au milieu d'un : un accent ou un emoji tient sur plusieurs octets. */
    private static void ligne(StringBuilder f, String contenu) {
        int octets = 0;
        for (int i = 0; i < contenu.length(); ) {
            String caractere = Character.toString(contenu.codePointAt(i));
            int taille = caractere.getBytes(StandardCharsets.UTF_8).length;
            if (octets + taille > LIGNE_MAX) {
                f.append("\r\n ");
                octets = 1;
            }
            f.append(caractere);
            octets += taille;
            i += caractere.length();
        }
        f.append("\r\n");
    }
}
