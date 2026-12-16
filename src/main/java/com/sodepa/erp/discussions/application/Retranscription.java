package com.sodepa.erp.discussions.application;

import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Le document d'une retranscription : qui a dit quoi, et à quel moment de la vidéo. */
final class Retranscription {

    /** Au-delà de ce silence, la même personne commence un nouveau paragraphe. */
    private static final long PAUSE_MS = 5_000;
    private static final int PARAGRAPHE_MAX = 900;
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("EEEE d MMMM yyyy 'à' HH'h'mm", Locale.FRENCH)
                    .withZone(ZoneId.of("Africa/Douala"));

    private Retranscription() {
    }

    /** @param debut en millisecondes depuis le début de la vidéo ; négatif, dit pendant qu'elle se lançait */
    record Intervention(long debut, long fin, String nom, String texte) {
    }

    /** Dans l'ordre où les paroles ont été dites, les phrases qui se suivent d'une même personne réunies. */
    static List<Intervention> enParagraphes(List<Intervention> phrases) {
        List<Intervention> paragraphes = new ArrayList<>();
        phrases.stream().filter(p -> !p.texte().isBlank()).sorted(Comparator.comparingLong(Intervention::debut))
                .forEach(p -> {
                    Intervention dernier = paragraphes.isEmpty() ? null : paragraphes.getLast();
                    String texte = p.texte().strip();
                    if (dernier != null && dernier.nom().equals(p.nom()) && p.debut() - dernier.fin() < PAUSE_MS
                            && dernier.texte().length() < PARAGRAPHE_MAX) {
                        paragraphes.set(paragraphes.size() - 1, new Intervention(dernier.debut(),
                                Math.max(dernier.fin(), p.fin()), p.nom(), dernier.texte() + " " + texte));
                    } else {
                        paragraphes.add(new Intervention(p.debut(), p.fin(), p.nom(), texte));
                    }
                });
        return paragraphes;
    }

    static byte[] docx(String sujet, Instant debut, List<Intervention> phrases) throws IOException {
        List<Intervention> paragraphes = enParagraphes(phrases);
        try (XWPFDocument document = new XWPFDocument(); ByteArrayOutputStream sortie = new ByteArrayOutputStream()) {
            XWPFParagraph titre = document.createParagraph();
            titre.setSpacingAfter(60);
            ecrire(titre, sujet, true, 16, null);
            XWPFParagraph date = document.createParagraph();
            date.setSpacingAfter(60);
            ecrire(date, "Retranscription de la réunion du " + DATE.format(debut), false, 11, "595959");
            List<String> noms = paragraphes.stream().map(Intervention::nom).distinct().sorted().toList();
            if (!noms.isEmpty()) {
                XWPFParagraph voix = document.createParagraph();
                voix.setSpacingAfter(60);
                ecrire(voix, "Ont parlé : " + String.join(", ", noms), false, 11, "595959");
            }
            XWPFParagraph avis = document.createParagraph();
            avis.setSpacingAfter(300);
            ecrire(avis, "Texte produit automatiquement à partir de l'enregistrement. Il peut contenir des erreurs :"
                    + " l'enregistrement fait foi.", false, 10, "595959");
            if (paragraphes.isEmpty()) {
                ecrire(document.createParagraph(), "Aucune parole n'a été reconnue.", false, 11, null);
            }
            for (Intervention p : paragraphes) {
                XWPFParagraph paragraphe = document.createParagraph();
                paragraphe.setAlignment(ParagraphAlignment.LEFT);
                paragraphe.setSpacingAfter(160);
                ecrire(paragraphe, "[" + instant(Math.max(0, p.debut())) + "] ", false, 10, "595959");
                ecrire(paragraphe, p.nom() + " : ", true, 11, null);
                ecrire(paragraphe, p.texte(), false, 11, null);
            }
            document.write(sortie);
            return sortie.toByteArray();
        }
    }

    private static void ecrire(XWPFParagraph paragraphe, String texte, boolean gras, int taille, String couleur) {
        XWPFRun run = paragraphe.createRun();
        run.setFontFamily("Calibri");
        run.setFontSize(taille);
        run.setBold(gras);
        if (couleur != null) {
            run.setColor(couleur);
        }
        run.setText(texte);
    }

    static String instant(long ms) {
        long s = ms / 1000;
        return "%02d:%02d:%02d".formatted(s / 3600, s / 60 % 60, s % 60);
    }
}
