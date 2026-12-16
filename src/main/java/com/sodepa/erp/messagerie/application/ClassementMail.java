package com.sodepa.erp.messagerie.application;

import com.sodepa.erp.messagerie.application.ClassementDocumentaire.Fichier;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieEntity;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.utils.Permissions;
import jakarta.mail.Flags;
import jakarta.mail.Folder;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Classe un mail de mes boîtes en courrier arrivé (GEC) ou en document (GED).
 *
 * <p>Le mail est rendu en PDF (en-têtes et corps nettoyé, images distantes
 * bloquées), le mail d'origine ({@code .eml}) et les pièces jointes sont ses
 * annexes. Une pièce que la GED refuse (archive, exécutable…) est écartée et
 * signalée ; le classement se fait quand même. Le mail reçoit ensuite le
 * mot-clé {@value #MOT_CLE}, qui le marque « classé » dans la boîte ; il peut
 * être classé de nouveau.</p>
 */
@Slf4j
@Service
public class ClassementMail {

    /** Mot-clé IMAP d'un mail classé. */
    public static final String MOT_CLE = "$Classe";
    static final ZoneId FUSEAU = ZoneId.of("Africa/Douala");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy 'à' HH:mm", Locale.FRENCH);

    public enum Cible {
        /** Courrier arrivé, enregistré par la GEC. */
        COURRIER,
        /** Document de la GED. */
        DOCUMENT
    }

    /**
     * Ce que demande l'utilisateur. Le titre est l'objet du mail s'il est vide.
     * Courrier : dossier, correspondant (sinon l'expéditeur du mail), unité
     * destinataire, priorité, référence. Document : type, dossier, unité,
     * métadonnées du type.
     */
    public record Demande(Cible cible, String titre, String description, UUID dossierId, String niveauConfidentialite,
                          UUID correspondantId, String uniteDestinataireCode, String priorite,
                          String referenceExterne, UUID typeDocumentId, String typeDocumentCode,
                          String uniteEmettriceCode, Map<String, Object> metadonnees) {
    }

    public record PieceEcartee(String nom, String raison) {
    }

    /** Ce qui a été classé : l'identifiant et le numéro dans la GEC ou la GED. */
    public record Resultat(Cible cible, UUID id, UUID documentId, String numero, int annexes,
                           List<PieceEcartee> piecesEcartees, boolean marque) {
    }

    /** Le mail tel qu'il est lu, avant classement. */
    record Lu(byte[] brut, String objet, List<LectureMime.Adresse> de, List<LectureMime.Adresse> a,
              List<LectureMime.Adresse> cc, Instant envoye, Instant recu, String html, String texte,
              List<LectureMime.Fichier> pieces) {
    }

    private final ConnexionBoite connexion;
    private final ClassementDocumentaire documentaire;
    private final UtilsService utilsService;

    public ClassementMail(ConnexionBoite connexion, ClassementDocumentaire documentaire, UtilsService utilsService) {
        this.connexion = connexion;
        this.documentaire = documentaire;
        this.utilsService = utilsService;
    }

    public Resultat classer(UUID boiteId, String dossier, long uid, Demande demande, String adresseIp) {
        if (demande == null || demande.cible() == null) {
            throw new RequeteInvalideException("CIBLE_REQUISE", "Classer en courrier (GEC) ou en document (GED) ?");
        }
        // Le droit de la cible d'abord : sans lui, ni lecture ni conversion.
        utilsService.hasPermission(demande.cible() == Cible.COURRIER
                ? Permissions.MANAGE_GEC_COURRIER : Permissions.ARCHIVE_DOCUMENT_GED);
        BoiteMessagerieEntity boite = connexion.boite(boiteId);
        Lu lu = lire(boite, dossier, uid);

        String titre = titre(demande.titre(), lu.objet());
        Fichier principal = new Fichier(nomDeFichier(titre) + ".pdf", documentaire.pdf(html(lu, boite)));
        List<Fichier> annexes = new ArrayList<>();
        List<PieceEcartee> ecartees = new ArrayList<>();
        retenir(new Fichier(nomDeFichier(titre) + ".eml", lu.brut()), "Mail d'origine", annexes, ecartees);
        int n = 1;
        for (LectureMime.Fichier piece : lu.pieces()) {
            String nom = piece.nom() != null && !piece.nom().isBlank() ? piece.nom() : "piece-" + n;
            n++;
            retenir(new Fichier(nom, piece.contenu()), nom, annexes, ecartees);
        }

        ClassementDocumentaire.Classe classe = switch (demande.cible()) {
            case COURRIER -> documentaire.courrier(new ClassementDocumentaire.Courrier(
                    titre, description(demande.description(), lu, boite), demande.dossierId(),
                    demande.correspondantId(), expediteur(lu.de()), demande.uniteDestinataireCode(),
                    demande.priorite(), demande.niveauConfidentialite(), demande.referenceExterne(),
                    jour(lu.envoye()), jour(lu.recu()), principal, annexes), adresseIp);
            case DOCUMENT -> documentaire.document(new ClassementDocumentaire.Document(
                    titre, description(demande.description(), lu, boite), demande.dossierId(),
                    demande.typeDocumentId(), demande.typeDocumentCode(), demande.niveauConfidentialite(),
                    demande.uniteEmettriceCode(), demande.metadonnees(), principal, annexes), adresseIp);
        };
        log.info("Mail {} du dossier {} de la boîte {} classé en {} {} par {} ({} annexe(s), {} écartée(s))",
                uid, dossier, boite.getAdresse(), demande.cible(), classe.numero(), connexion.auteur(),
                annexes.size(), ecartees.size());
        boolean marque = marquer(boite, dossier, uid);
        return new Resultat(demande.cible(), classe.id(), classe.documentId(), classe.numero(), annexes.size(),
                List.copyOf(ecartees), marque);
    }

    private void retenir(Fichier fichier, String nom, List<Fichier> annexes, List<PieceEcartee> ecartees) {
        documentaire.refus(fichier).ifPresentOrElse(
                raison -> ecartees.add(new PieceEcartee(nom, raison)),
                () -> annexes.add(fichier));
    }

    private Lu lire(BoiteMessagerieEntity boite, String dossier, long uid) {
        return connexion.avecBoite(boite, store -> {
            Folder f = connexion.ouvrir(store, dossier, Folder.READ_ONLY);
            try {
                Message m = ConnexionBoite.parUid(f, uid);
                ByteArrayOutputStream brut = new ByteArrayOutputStream();
                m.writeTo(brut);
                LectureMime.Contenu contenu = LectureMime.contenu(m);
                List<LectureMime.Fichier> pieces = new ArrayList<>();
                for (LectureMime.PieceJointe p : contenu.piecesJointes()) {
                    if (!p.enLigne()) {
                        LectureMime.Fichier fichier = LectureMime.piece(m, p.index());
                        if (fichier != null) {
                            pieces.add(fichier);
                        }
                    }
                }
                return new Lu(brut.toByteArray(), m.getSubject(), LectureMime.adresses(m.getFrom()),
                        LectureMime.adresses(m.getRecipients(Message.RecipientType.TO)),
                        LectureMime.adresses(m.getRecipients(Message.RecipientType.CC)),
                        m.getSentDate() != null ? m.getSentDate().toInstant() : null,
                        m.getReceivedDate() != null ? m.getReceivedDate().toInstant() : null,
                        contenu.html(), contenu.texte(), pieces);
            } finally {
                ConnexionBoite.fermer(f);
            }
        });
    }

    /** Marque le mail « classé » ; un échec ne défait pas le classement. */
    private boolean marquer(BoiteMessagerieEntity boite, String dossier, long uid) {
        try {
            return connexion.avecBoite(boite, store -> {
                Folder f = connexion.ouvrir(store, dossier, Folder.READ_WRITE);
                try {
                    ConnexionBoite.parUid(f, uid).setFlags(new Flags(MOT_CLE), true);
                    return true;
                } finally {
                    ConnexionBoite.fermer(f);
                }
            });
        } catch (RuntimeException e) {
            log.warn("Mail {} de {} classé mais non marqué : {}", uid, boite.getAdresse(), e.getMessage());
            return false;
        }
    }

    /** Vrai si le mail porte le mot-clé des mails classés. */
    static boolean classe(Message m) throws MessagingException {
        return m.getFlags().contains(MOT_CLE);
    }

    // ---- Le PDF -----------------------------------------------------------------------------------------------

    /** Une page autonome : en-têtes, puis le corps nettoyé, sans aucune ressource distante. */
    static String html(Lu lu, BoiteMessagerieEntity boite) {
        StringBuilder h = new StringBuilder(4096);
        h.append("<!DOCTYPE html><html lang=\"fr\"><head><meta charset=\"utf-8\"><title>")
                .append(echapper(titre(null, lu.objet())))
                .append("</title><style>body{font-family:Arial,Helvetica,sans-serif;font-size:11pt;color:#1d1d1f}")
                .append("table.entetes{border-collapse:collapse;margin-bottom:12pt}")
                .append("table.entetes th{text-align:left;vertical-align:top;padding:2pt 10pt 2pt 0;color:#6e6e73;")
                .append("font-weight:600;white-space:nowrap}table.entetes td{padding:2pt 0}")
                .append("pre{white-space:pre-wrap;font-family:inherit}</style></head><body>")
                .append("<table class=\"entetes\">");
        ligne(h, "De", adresses(lu.de()));
        ligne(h, "À", adresses(lu.a()));
        ligne(h, "Cc", adresses(lu.cc()));
        ligne(h, "Date", lu.envoye() != null ? DATE.format(lu.envoye().atZone(FUSEAU)) : null);
        ligne(h, "Objet", titre(null, lu.objet()));
        ligne(h, "Boîte", boite.getAdresse());
        if (!lu.pieces().isEmpty()) {
            List<String> noms = new ArrayList<>();
            for (LectureMime.Fichier p : lu.pieces()) {
                noms.add((p.nom() != null ? p.nom() : "pièce") + " (" + taille(p.contenu().length) + ")");
            }
            ligne(h, "Pièces jointes", String.join(", ", noms));
        }
        h.append("</table><hr>");
        if (lu.html() != null) {
            h.append(NettoyageHtml.nettoyer(lu.html(), false).html());
        } else {
            h.append("<pre>").append(echapper(lu.texte() != null ? lu.texte() : "")).append("</pre>");
        }
        return h.append("</body></html>").toString();
    }

    private static void ligne(StringBuilder h, String libelle, String valeur) {
        if (valeur != null && !valeur.isBlank()) {
            h.append("<tr><th>").append(echapper(libelle)).append("</th><td>").append(echapper(valeur))
                    .append("</td></tr>");
        }
    }

    static String echapper(String s) {
        StringBuilder r = new StringBuilder(s.length() + 16);
        for (char c : s.toCharArray()) {
            switch (c) {
                case '<' -> r.append("&lt;");
                case '>' -> r.append("&gt;");
                case '&' -> r.append("&amp;");
                case '"' -> r.append("&quot;");
                case '\'' -> r.append("&#39;");
                default -> r.append(c);
            }
        }
        return r.toString();
    }

    private static String adresses(List<LectureMime.Adresse> liste) {
        List<String> r = new ArrayList<>();
        for (LectureMime.Adresse a : liste) {
            r.add(a.nom() != null && !a.nom().isBlank() ? a.nom() + " <" + a.adresse() + ">" : a.adresse());
        }
        return String.join(", ", r);
    }

    private static String taille(int octets) {
        if (octets < 1024) {
            return octets + " o";
        }
        if (octets < 1024 * 1024) {
            return (octets / 1024) + " Ko";
        }
        return String.format(Locale.FRENCH, "%.1f Mo", octets / (1024.0 * 1024.0));
    }

    // ---- Champs -----------------------------------------------------------------------------------------------

    static String titre(String demande, String objet) {
        String t = demande != null && !demande.isBlank() ? demande.strip()
                : objet != null && !objet.isBlank() ? objet.strip() : "(sans objet)";
        return t.length() > 300 ? t.substring(0, 300) : t;
    }

    /** L'expéditeur du mail, « Nom <adresse> », pour un courrier sans correspondant choisi. */
    static String expediteur(List<LectureMime.Adresse> de) {
        return de.isEmpty() ? null : adresses(de.subList(0, 1));
    }

    private static String description(String demande, Lu lu, BoiteMessagerieEntity boite) {
        if (demande != null && !demande.isBlank()) {
            return demande.strip();
        }
        Instant quand = lu.recu() != null ? lu.recu() : lu.envoye();
        return "Courriel reçu dans la boîte " + boite.getAdresse()
                + (quand != null ? " le " + DATE.format(quand.atZone(FUSEAU)) : "") + ".";
    }

    private static LocalDate jour(Instant instant) {
        return instant == null ? null : instant.atZone(FUSEAU).toLocalDate();
    }

    /** Un nom de fichier sûr, tiré du titre : lettres sans accents, chiffres, tirets. */
    static String nomDeFichier(String titre) {
        String sansAccents = java.text.Normalizer.normalize(titre, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        String nom = sansAccents.replaceAll("[^A-Za-z0-9-]+", "_").replaceAll("^_+|_+$", "");
        if (nom.isEmpty()) {
            nom = "courriel";
        }
        return nom.length() > 80 ? nom.substring(0, 80) : nom;
    }

}
