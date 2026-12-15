package com.sodepa.erp.messagerie.application;

import jakarta.mail.Address;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.internet.ContentDisposition;
import jakarta.mail.internet.ContentType;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimePart;
import jakarta.mail.internet.MimeUtility;
import jakarta.mail.internet.ParseException;

import java.io.IOException;
import java.io.InputStream;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lecture du contenu MIME d'un mail : corps à afficher et pièces jointes.
 *
 * <p>Dans une alternative, le HTML l'emporte sur le texte ; le texte reste
 * gardé, pour citer le mail dans une réponse. Les pièces sont numérotées dans
 * l'ordre du parcours, qui ne change pas d'une lecture à l'autre : ce numéro
 * sert à les télécharger.</p>
 */
public final class LectureMime {

    /** Au-delà, un corps n'est pas affiché en entier : il est tronqué. */
    static final int TAILLE_MAX_CORPS = 2 * 1024 * 1024;
    /** Images intégrées reprises dans le HTML : au-delà, elles restent de simples pièces. */
    static final int TAILLE_MAX_IMAGE_INTEGREE = 2 * 1024 * 1024;
    static final int TAILLE_MAX_IMAGES_INTEGREES = 6 * 1024 * 1024;

    private static final Set<String> IMAGES_AFFICHABLES =
            Set.of("image/png", "image/jpeg", "image/jpg", "image/gif", "image/webp", "image/bmp");
    private static final Pattern CID = Pattern.compile("cid:([^\"'\\s)>]+)", Pattern.CASE_INSENSITIVE);

    private LectureMime() {
    }

    public record Adresse(String nom, String adresse) {
    }

    /**
     * Une pièce jointe. {@code enLigne} : une image affichée dans le corps du
     * mail, que l'écran n'a pas besoin de lister.
     */
    public record PieceJointe(int index, String nom, String type, int taille, boolean enLigne, String contentId) {
    }

    public record Contenu(String html, String texte, List<PieceJointe> piecesJointes) {
    }

    /** Le contenu d'une pièce, pour la télécharger ou la transférer. */
    public record Fichier(String nom, String type, byte[] contenu) {
    }

    static List<Adresse> adresses(Address[] brutes) {
        if (brutes == null) {
            return List.of();
        }
        return Arrays.stream(brutes)
                .map(a -> a instanceof InternetAddress ia
                        ? new Adresse(ia.getPersonal(), ia.getAddress())
                        : new Adresse(null, a.toString()))
                .toList();
    }

    /** Corps et pièces ; les images intégrées ({@code cid:}) sont reprises dans le HTML. */
    static Contenu contenu(Message message) throws MessagingException, IOException {
        Collecte c = collecter(message);
        List<PieceJointe> pieces = new ArrayList<>(c.pieces.size());
        String html = c.html;
        int budget = TAILLE_MAX_IMAGES_INTEGREES;
        for (int i = 0; i < c.pieces.size(); i++) {
            PieceJointe p = c.pieces.get(i);
            boolean integree = false;
            if (html != null && p.contentId() != null && IMAGES_AFFICHABLES.contains(p.type())
                    && html.toLowerCase(Locale.ROOT).contains("cid:" + p.contentId().toLowerCase(Locale.ROOT))) {
                byte[] octets = lire(c.parties.get(i), TAILLE_MAX_IMAGE_INTEGREE + 1);
                if (octets.length <= TAILLE_MAX_IMAGE_INTEGREE && octets.length <= budget) {
                    budget -= octets.length;
                    html = remplacerCid(html, p.contentId(),
                            "data:" + p.type() + ";base64," + Base64.getEncoder().encodeToString(octets));
                    integree = true;
                }
            }
            pieces.add(new PieceJointe(p.index(), p.nom(), p.type(), p.taille(), integree, p.contentId()));
        }
        return new Contenu(html, c.texte, List.copyOf(pieces));
    }

    /** Le contenu de la pièce numéro {@code index}. */
    static Fichier piece(Message message, int index) throws MessagingException, IOException {
        Collecte c = collecter(message);
        if (index < 0 || index >= c.pieces.size()) {
            return null;
        }
        PieceJointe p = c.pieces.get(index);
        return new Fichier(p.nom(), p.type(), lire(c.parties.get(index), Integer.MAX_VALUE));
    }

    private static String remplacerCid(String html, String contentId, String donnees) {
        Matcher m = CID.matcher(html);
        StringBuilder sortie = new StringBuilder();
        while (m.find()) {
            String trouve = m.group(1);
            boolean meme = trouve.equalsIgnoreCase(contentId)
                    || java.net.URLDecoder.decode(trouve, StandardCharsets.UTF_8).equalsIgnoreCase(contentId);
            m.appendReplacement(sortie, Matcher.quoteReplacement(meme ? donnees : m.group()));
        }
        m.appendTail(sortie);
        return sortie.toString();
    }

    private static final class Collecte {
        private String html;
        private String texte;
        private final List<PieceJointe> pieces = new ArrayList<>();
        private final List<Part> parties = new ArrayList<>();
    }

    private static Collecte collecter(Message message) throws MessagingException, IOException {
        Collecte c = new Collecte();
        parcourir(message, c);
        return c;
    }

    private static void parcourir(Part part, Collecte c) throws MessagingException, IOException {
        String nom = nomDeFichier(part);
        boolean attachement = Part.ATTACHMENT.equalsIgnoreCase(part.getDisposition());
        if (part.isMimeType("multipart/*")) {
            Multipart multi = (Multipart) part.getContent();
            for (int i = 0; i < multi.getCount(); i++) {
                parcourir(multi.getBodyPart(i), c);
            }
            return;
        }
        if (!attachement && nom == null && part.isMimeType("text/html") && c.html == null) {
            c.html = lireTexte(part);
            return;
        }
        if (!attachement && nom == null && part.isMimeType("text/plain") && c.texte == null) {
            c.texte = lireTexte(part);
            return;
        }
        // Le reste est une pièce : y compris le corps d'un mail qui n'est ni texte ni multipart.
        String contentId = part instanceof MimePart mp ? mp.getContentID() : null;
        c.pieces.add(new PieceJointe(c.pieces.size(), nom != null ? nom : nomParDefaut(part), type(part),
                part.getSize(), false, contentId == null ? null : contentId.replaceAll("^<|>$", "")));
        c.parties.add(part);
    }

    /**
     * Nom de la pièce, lu dans ses propres en-têtes MIME.
     *
     * <p>Pas dans la structure résumée que renvoie le serveur IMAP : Dovecot y
     * décode déjà les noms codés (RFC 2231) et les rend en UTF-8 brut, que le
     * client IMAP lit comme du Latin-1 — « décembre » devenait « dÃ©cembre ».</p>
     */
    private static String nomDeFichier(Part part) throws MessagingException {
        String nom = parametre(part, "Content-Disposition", "filename");
        if (nom == null) {
            nom = parametre(part, "Content-Type", "name");
        }
        if (nom == null) {
            nom = part.getFileName();
        }
        if (nom == null) {
            return null;
        }
        try {
            return MimeUtility.decodeText(nom);
        } catch (UnsupportedEncodingException e) {
            return nom;
        }
    }

    private static String parametre(Part part, String entete, String nom) throws MessagingException {
        String[] valeurs = part.getHeader(entete);
        if (valeurs == null || valeurs.length == 0) {
            return null;
        }
        try {
            return entete.equals("Content-Type")
                    ? new ContentType(valeurs[0]).getParameter(nom)
                    : new ContentDisposition(valeurs[0]).getParameter(nom);
        } catch (ParseException e) {
            return null;
        }
    }

    private static String nomParDefaut(Part part) throws MessagingException {
        return part.isMimeType("message/rfc822") ? "message.eml" : "piece-jointe";
    }

    private static String type(Part part) throws MessagingException {
        String type = part.getContentType();
        if (type == null) {
            return "application/octet-stream";
        }
        int i = type.indexOf(';');
        return (i >= 0 ? type.substring(0, i) : type).trim().toLowerCase(Locale.ROOT);
    }

    private static byte[] lire(Part part, int maximum) throws MessagingException, IOException {
        try (InputStream flux = part.getInputStream()) {
            return flux.readNBytes(maximum);
        }
    }

    private static String lireTexte(Part part) throws MessagingException, IOException {
        Object contenu;
        try {
            contenu = part.getContent();
        } catch (UnsupportedEncodingException e) {
            // Jeu de caractères inconnu de Java : on lit les octets comme de l'UTF-8.
            contenu = new String(lire(part, TAILLE_MAX_CORPS), StandardCharsets.UTF_8);
        }
        String texte = contenu instanceof String s ? s : "";
        return texte.length() > TAILLE_MAX_CORPS ? texte.substring(0, TAILLE_MAX_CORPS) : texte;
    }
}
