package com.sodepa.erp.budgetaire.exercice.infrastructure.adapter;

import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Acte signé qui fait avancer l'exercice : la résolution du Conseil
 * d'Administration (US-BUD-102) ou la décision exécutoire du Directeur
 * Général (US-BUD-103). Les deux se saisissent de la même façon (numéro,
 * date, PDF signé) et se contrôlent par les mêmes règles ; seuls les codes
 * d'erreur et les mots changent.
 */
enum ActeSigne {

    RESOLUTION_CA("RESOLUTION", "dateResolution", "la résolution",
            "Indiquez le numéro de la résolution du CA, sa date et joignez le document signé."),
    DECISION_EXECUTOIRE("DECISION", "dateDecision", "la décision",
            "Indiquez le numéro de la décision exécutoire, sa date et joignez le document signé.");

    /** Taille maximale d'un acte : un scan de quelques pages. */
    static final long TAILLE_MAX = 10L * 1024 * 1024;

    /** Longueur maximale du numéro (colonnes {@code *_reference}). */
    static final int REFERENCE_MAX = 50;

    /**
     * Extension sous laquelle la GED archive l'acte : sa nature est contrôlée
     * ici, par sa signature, et non par le nom du fichier envoyé (#223).
     */
    static final String EXTENSION = "pdf";

    private static final byte[] SIGNATURE_PDF = "%PDF-".getBytes(StandardCharsets.US_ASCII);

    /** Préfixe des codes d'erreur : {@code RESOLUTION_PAS_PDF}, {@code DECISION_PAS_PDF}… */
    final String prefixe;
    /** Nom du champ de date dans la requête, signalé s'il manque. */
    private final String champDate;
    /** « la résolution », « la décision ». */
    private final String nom;
    private final String messageIncomplet;

    ActeSigne(String prefixe, String champDate, String nom, String messageIncomplet) {
        this.prefixe = prefixe;
        this.champDate = champDate;
        this.nom = nom;
        this.messageIncomplet = messageIncomplet;
    }

    /**
     * Contrôle la saisie : numéro, date et document sont obligatoires, et les
     * manquants sont tous signalés d'un coup, sous {@code details.champsManquants}.
     * Le document doit être un PDF de taille raisonnable. Rend le numéro, sans
     * espaces autour.
     */
    String controler(String referenceSaisie, LocalDate date, MultipartFile document) {
        String reference = referenceSaisie == null ? "" : referenceSaisie.strip();
        List<String> manquants = new ArrayList<>();
        if (reference.isEmpty()) {
            manquants.add("reference");
        }
        if (date == null) {
            manquants.add(champDate);
        }
        if (document == null || document.isEmpty()) {
            manquants.add("document");
        }
        if (!manquants.isEmpty()) {
            throw new RequeteInvalideException(prefixe + "_INCOMPLETE", messageIncomplet,
                    Map.of("champsManquants", manquants));
        }
        if (reference.length() > REFERENCE_MAX) {
            throw new RequeteInvalideException(prefixe + "_REFERENCE_TROP_LONGUE",
                    "Le numéro de " + nom + " ne dépasse pas " + REFERENCE_MAX + " caractères.");
        }
        if (document.getSize() > TAILLE_MAX) {
            throw new RequeteInvalideException(prefixe + "_TROP_VOLUMINEUSE",
                    majuscule(nom) + " dépasse " + TAILLE_MAX / (1024 * 1024) + " Mo.");
        }
        if (!estUnPdf(document)) {
            throw new RequeteInvalideException(prefixe + "_PAS_PDF", "Joignez " + nom + " signée au format PDF.");
        }
        return reference;
    }

    /**
     * Type déduit du contenu, pas de celui déclaré par le navigateur à
     * l'archivage : un type choisi par l'auteur de la pièce ne doit pas
     * décider de la manière dont le navigateur du lecteur l'ouvre.
     */
    static String typeMime(byte[] contenu) {
        boolean pdf = contenu.length >= SIGNATURE_PDF.length
                && Arrays.equals(Arrays.copyOf(contenu, SIGNATURE_PDF.length), SIGNATURE_PDF);
        return pdf ? "application/pdf" : "application/octet-stream";
    }

    /** Lu dans le contenu, pas dans le type déclaré par le navigateur. */
    private static boolean estUnPdf(MultipartFile document) {
        try (InputStream flux = document.getInputStream()) {
            return Arrays.equals(flux.readNBytes(SIGNATURE_PDF.length), SIGNATURE_PDF);
        } catch (IOException e) {
            return false;
        }
    }

    private static String majuscule(String texte) {
        return Character.toUpperCase(texte.charAt(0)) + texte.substring(1);
    }
}
