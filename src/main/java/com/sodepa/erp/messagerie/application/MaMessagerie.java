package com.sodepa.erp.messagerie.application;

import com.sodepa.erp.messagerie.application.ConnexionBoite.Role;
import com.sodepa.erp.messagerie.config.MessagerieProperties;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieEntity;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import jakarta.activation.DataHandler;
import jakarta.mail.FetchProfile;
import jakarta.mail.Flags;
import jakarta.mail.Folder;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.Store;
import jakarta.mail.Transport;
import jakarta.mail.UIDFolder;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import jakarta.mail.search.BodyTerm;
import jakarta.mail.search.FromStringTerm;
import jakarta.mail.search.OrTerm;
import jakarta.mail.search.RecipientStringTerm;
import jakarta.mail.search.SearchTerm;
import jakarta.mail.search.SubjectTerm;
import jakarta.mail.util.ByteArrayDataSource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * La boîte de la personne connectée : lire, ranger, chercher, envoyer.
 *
 * <p>La boîte est toujours celle du compte du jeton ({@link ConnexionBoite}) :
 * personne ne lit ici le courrier d'un autre.</p>
 */
@Slf4j
@Service
public class MaMessagerie {

    public static final String RECEPTION = Role.RECEPTION.name();
    public static final String ENVOYES = Role.ENVOYES.name();
    static final int TAILLE_PAGE_MAX = 100;
    static final int DESTINATAIRES_MAX = 50;
    static final int RESULTATS_MAX = 100;
    static final int UIDS_MAX = 500;

    private final ConnexionBoite connexion;
    private final MessagerieProperties proprietes;

    public MaMessagerie(ConnexionBoite connexion, MessagerieProperties proprietes) {
        this.connexion = connexion;
        this.proprietes = proprietes;
    }

    // ---- Réponses -------------------------------------------------------------------------------------------

    /** État de ma boîte, pour le compteur : {@code disponible} est faux si je n'en ai pas (encore). */
    public record Resume(boolean disponible, String adresse, int nonLus) {
    }

    /**
     * Une boîte que j'ouvre. {@code disponible} est faux si elle n'est pas
     * encore créée ou si le serveur ne répond pas pour elle : la liste reste
     * lisible.
     */
    public record BoiteOuverte(UUID id, String adresse, String nomAffiche, BoiteMessagerieEntity.Type type,
                               boolean disponible, int nonLus) {
    }

    public record Page(String dossier, int total, int page, int taille, List<Apercu> messages) {
    }

    public record Apercu(String dossier, long uid, List<LectureMime.Adresse> de, List<LectureMime.Adresse> a,
                         String objet, Instant date, boolean lu, boolean repondu, boolean piecesJointes,
                         int taille, boolean classe) {
    }

    public record Detail(long uid, String dossier, List<LectureMime.Adresse> de, List<LectureMime.Adresse> a,
                         List<LectureMime.Adresse> cc, List<LectureMime.Adresse> repondreA, String objet,
                         Instant date, boolean lu, String html, String texte, int imagesBloquees,
                         List<LectureMime.PieceJointe> piecesJointes, boolean classe) {
    }

    /**
     * Un message à envoyer. {@code transfert} reprend des pièces d'un message
     * de ma boîte (numéros de {@link LectureMime.PieceJointe#index()}).
     */
    public record Envoi(List<String> a, List<String> cc, String objet, String texte, ReponseA reponseA,
                        Transfert transfert) {
        public Envoi(List<String> a, List<String> cc, String objet, String texte, ReponseA reponseA) {
            this(a, cc, objet, texte, reponseA, null);
        }
    }

    public record ReponseA(String dossier, long uid) {
    }

    public record Transfert(String dossier, long uid, List<Integer> pieces) {
    }

    public record Envoye(String messageId, Instant date) {
    }

    public record Selection(String dossier, List<Long> uids) {
    }

    // ---- Lecture --------------------------------------------------------------------------------------------

    public Resume resume() {
        BoiteMessagerieEntity boite = connexion.trouverMaBoite().orElse(null);
        if (boite == null || boite.getStatut() != BoiteMessagerieEntity.Statut.ACTIVE) {
            return new Resume(false, boite == null ? null : boite.getAdresse(), 0);
        }
        return connexion.avecBoite(boite, store -> {
            Folder reception = store.getFolder("INBOX");
            return new Resume(true, boite.getAdresse(), Math.max(0, reception.getUnreadMessageCount()));
        });
    }

    /** Mes boîtes avec leurs non-lus : la mienne d'abord, puis les partagées de mes postes. */
    public List<BoiteOuverte> mesBoites() {
        List<BoiteOuverte> liste = new ArrayList<>();
        for (BoiteMessagerieEntity b : connexion.mesBoites()) {
            int nonLus = -1;
            if (b.getStatut() == BoiteMessagerieEntity.Statut.ACTIVE) {
                try {
                    nonLus = connexion.avecBoite(b, store ->
                            Math.max(0, store.getFolder("INBOX").getUnreadMessageCount()));
                } catch (ApiException e) {
                    log.warn("Non-lus de la boîte {} indisponibles : {}", b.getAdresse(), e.getMessage());
                }
            }
            liste.add(new BoiteOuverte(b.getId(), b.getAdresse(), b.getNomAffiche(), b.getType(), nonLus >= 0,
                    Math.max(0, nonLus)));
        }
        return liste;
    }

    /** Les messages d'un dossier, du plus récent au plus ancien. */
    public Page messages(UUID boite, String dossier, int page, int taille) {
        int t = Math.clamp(taille, 1, TAILLE_PAGE_MAX);
        int p = Math.max(0, page);
        return connexion.avecBoite(connexion.boite(boite), store -> {
            Folder f = connexion.ouvrir(store, dossier, Folder.READ_ONLY);
            try {
                String id = ConnexionBoite.identifiant(f);
                int total = f.getMessageCount();
                int fin = total - p * t;
                if (fin < 1) {
                    return new Page(id, total, p, t, List.of());
                }
                Message[] lot = f.getMessages(Math.max(1, fin - t + 1), fin);
                List<Apercu> apercus = apercus(f, id, lot);
                return new Page(id, total, p, t, apercus.reversed());
            } finally {
                ConnexionBoite.fermer(f);
            }
        });
    }

    /** Un message en entier ; l'ouvrir le marque comme lu, comme dans tout client de messagerie. */
    public Detail message(UUID boite, String dossier, long uid, boolean imagesDistantes) {
        return connexion.avecBoite(connexion.boite(boite), store -> {
            Folder f = connexion.ouvrir(store, dossier, Folder.READ_WRITE);
            try {
                Message m = ConnexionBoite.parUid(f, uid);
                LectureMime.Contenu contenu = LectureMime.contenu(m);
                if (!m.isSet(Flags.Flag.SEEN)) {
                    m.setFlag(Flags.Flag.SEEN, true);
                }
                NettoyageHtml.Resultat html = NettoyageHtml.nettoyer(contenu.html(), imagesDistantes);
                String texte = contenu.texte() != null ? contenu.texte() : NettoyageHtml.texte(contenu.html());
                return new Detail(uid, ConnexionBoite.identifiant(f), LectureMime.adresses(m.getFrom()),
                        LectureMime.adresses(m.getRecipients(Message.RecipientType.TO)),
                        LectureMime.adresses(m.getRecipients(Message.RecipientType.CC)),
                        LectureMime.adresses(m.getReplyTo()), m.getSubject(), date(m), true,
                        contenu.html() == null ? null : html.html(), texte, html.imagesBloquees(),
                        contenu.piecesJointes(), ClassementMail.classe(m));
            } finally {
                ConnexionBoite.fermer(f);
            }
        });
    }

    /** Une pièce jointe d'un de mes messages, pour la télécharger. */
    public LectureMime.Fichier piece(UUID boite, String dossier, long uid, int index) {
        return connexion.avecBoite(connexion.boite(boite), store -> {
            Folder f = connexion.ouvrir(store, dossier, Folder.READ_ONLY);
            try {
                LectureMime.Fichier fichier = LectureMime.piece(ConnexionBoite.parUid(f, uid), index);
                if (fichier == null) {
                    throw new RessourceIntrouvableException("Pièce jointe introuvable.");
                }
                return fichier;
            } finally {
                ConnexionBoite.fermer(f);
            }
        });
    }

    public void marquerLu(UUID boite, String dossier, long uid, boolean lu) {
        connexion.avecBoite(connexion.boite(boite), store -> {
            Folder f = connexion.ouvrir(store, dossier, Folder.READ_WRITE);
            try {
                ConnexionBoite.parUid(f, uid).setFlag(Flags.Flag.SEEN, lu);
                return null;
            } finally {
                ConnexionBoite.fermer(f);
            }
        });
    }

    // ---- Rangement ------------------------------------------------------------------------------------------

    /** Déplace des messages vers un autre de mes dossiers. */
    public void deplacer(UUID boite, Selection selection, String vers) {
        long[] uids = uids(selection);
        connexion.avecBoite(connexion.boite(boite), store -> {
            Folder source = connexion.ouvrir(store, selection.dossier(), Folder.READ_WRITE);
            try {
                Folder cible = connexion.dossier(store, vers);
                if (!cible.exists() || !ConnexionBoite.selectionnable(cible)) {
                    if (Role.de(vers).isEmpty()) {
                        throw new RessourceIntrouvableException("Dossier introuvable : " + vers);
                    }
                    cible.create(Folder.HOLDS_MESSAGES);
                }
                if (cible.getFullName().equals(source.getFullName())) {
                    return null;
                }
                Message[] messages = existants(source, uids);
                if (messages.length > 0) {
                    ConnexionBoite.deplacer(source, messages, cible);
                }
                return null;
            } finally {
                ConnexionBoite.fermer(source);
            }
        });
    }

    /**
     * Supprime des messages : ils passent à la corbeille ; depuis la corbeille,
     * ils sont effacés pour de bon.
     */
    public void supprimer(UUID boite, Selection selection) {
        long[] uids = uids(selection);
        connexion.avecBoite(connexion.boite(boite), store -> {
            Folder source = connexion.ouvrir(store, selection.dossier(), Folder.READ_WRITE);
            try {
                Message[] messages = existants(source, uids);
                if (messages.length == 0) {
                    return null;
                }
                if (ConnexionBoite.role(source) == Role.CORBEILLE) {
                    ConnexionBoite.effacer(source, messages);
                    log.info("{} message(s) effacé(s) de la corbeille", messages.length);
                } else {
                    Folder corbeille = connexion.parRole(store, Role.CORBEILLE);
                    if (!corbeille.exists()) {
                        corbeille.create(Folder.HOLDS_MESSAGES);
                    }
                    ConnexionBoite.deplacer(source, messages, corbeille);
                }
                return null;
            } finally {
                ConnexionBoite.fermer(source);
            }
        });
    }

    // ---- Recherche ------------------------------------------------------------------------------------------

    /**
     * Cherche dans l'objet, l'expéditeur, les destinataires et le corps. Sans
     * dossier, dans tous mes dossiers sauf la corbeille et les indésirables.
     * Les plus récents d'abord, {@value #RESULTATS_MAX} au plus.
     */
    public List<Apercu> rechercher(UUID boite, String texte, String dossier) {
        String q = texte == null ? "" : texte.strip();
        if (q.length() < 2 || q.length() > 200) {
            throw new RequeteInvalideException("RECHERCHE_INVALIDE",
                    "La recherche porte sur 2 à 200 caractères.");
        }
        SearchTerm critere = new OrTerm(new SearchTerm[]{new SubjectTerm(q), new FromStringTerm(q),
                new RecipientStringTerm(Message.RecipientType.TO, q),
                new RecipientStringTerm(Message.RecipientType.CC, q), new BodyTerm(q)});
        return connexion.avecBoite(connexion.boite(boite), store -> {
            List<Folder> dossiers = new ArrayList<>();
            if (dossier != null && !dossier.isBlank()) {
                dossiers.add(connexion.dossier(store, dossier));
            } else {
                for (Folder f : store.getDefaultFolder().list("*")) {
                    Role r = ConnexionBoite.role(f);
                    if (ConnexionBoite.selectionnable(f) && r != Role.CORBEILLE && r != Role.INDESIRABLES) {
                        dossiers.add(f);
                    }
                }
            }
            List<Apercu> trouves = new ArrayList<>();
            for (Folder f : dossiers) {
                if (!f.exists()) {
                    continue;
                }
                f.open(Folder.READ_ONLY);
                try {
                    Message[] resultats = f.search(critere);
                    int debut = Math.max(0, resultats.length - RESULTATS_MAX);
                    trouves.addAll(apercus(f, ConnexionBoite.identifiant(f),
                            Arrays.copyOfRange(resultats, debut, resultats.length)));
                } finally {
                    ConnexionBoite.fermer(f);
                }
            }
            return trouves.stream()
                    .sorted(Comparator.comparing(Apercu::date, Comparator.nullsLast(Comparator.reverseOrder())))
                    .limit(RESULTATS_MAX)
                    .toList();
        });
    }

    // ---- Envoi ----------------------------------------------------------------------------------------------

    public Envoye envoyer(UUID boite, Envoi envoi) {
        return envoyer(boite, envoi, List.of());
    }

    /**
     * Envoie un message au nom de la boîte, avec ses pièces jointes, puis en
     * garde une copie dans ses envoyés. Depuis une boîte partagée, le message
     * part au nom de la boîte ; l'auteur réel est journalisé. En réponse, le fil est conservé
     * (In-Reply-To, References) et le message d'origine est marqué « répondu ».
     * Le message entier, une fois encodé, ne dépasse pas la taille admise par
     * le serveur de mail.
     */
    public Envoye envoyer(UUID idBoite, Envoi envoi, List<LectureMime.Fichier> fichiers) {
        BoiteMessagerieEntity boite = connexion.boite(idBoite);
        List<InternetAddress> a = destinataires(envoi.a(), "a");
        List<InternetAddress> cc = destinataires(envoi.cc(), "cc");
        if (a.isEmpty()) {
            throw new RequeteInvalideException("DESTINATAIRE_REQUIS", "Indiquez au moins un destinataire.");
        }
        if (a.size() + cc.size() > DESTINATAIRES_MAX) {
            throw new RequeteInvalideException("TROP_DE_DESTINATAIRES",
                    "Pas plus de " + DESTINATAIRES_MAX + " destinataires par message.");
        }
        String objet = envoi.objet() == null ? "" : envoi.objet().strip();
        if (objet.length() > 255) {
            throw new RequeteInvalideException("OBJET_TROP_LONG", "L'objet ne peut dépasser 255 caractères.");
        }
        String texte = envoi.texte() == null ? "" : envoi.texte();
        long tailleMax = (long) proprietes.getTailleMaxMessageMo() * 1024 * 1024;
        long tailleBrute = texte.getBytes(StandardCharsets.UTF_8).length
                + fichiers.stream().mapToLong(f -> f.contenu().length).sum();
        if (tailleBrute > tailleMax) {
            throw tropGros();
        }
        Session session = connexion.sessionEnvoi(boite);
        return connexion.avecBoite(boite, store -> {
            Folder dossierOrigine = null;
            Folder dossierTransfert = null;
            try {
                Message origine = null;
                List<LectureMime.Fichier> pieces = new ArrayList<>(fichiers);
                if (envoi.reponseA() != null) {
                    dossierOrigine = connexion.ouvrir(store, envoi.reponseA().dossier(), Folder.READ_WRITE);
                    origine = ConnexionBoite.parUid(dossierOrigine, envoi.reponseA().uid());
                }
                if (envoi.transfert() != null && envoi.transfert().pieces() != null
                        && !envoi.transfert().pieces().isEmpty()) {
                    dossierTransfert = connexion.ouvrir(store, envoi.transfert().dossier(), Folder.READ_ONLY);
                    Message transfere = ConnexionBoite.parUid(dossierTransfert, envoi.transfert().uid());
                    for (Integer index : new LinkedHashSet<>(envoi.transfert().pieces())) {
                        LectureMime.Fichier f = LectureMime.piece(transfere, Objects.requireNonNull(index));
                        if (f == null) {
                            throw new RessourceIntrouvableException("Pièce jointe à transférer introuvable.");
                        }
                        pieces.add(f);
                    }
                }

                MimeMessage message = new MimeMessage(session);
                message.setFrom(expediteur(boite));
                message.setRecipients(Message.RecipientType.TO, a.toArray(InternetAddress[]::new));
                if (!cc.isEmpty()) {
                    message.setRecipients(Message.RecipientType.CC, cc.toArray(InternetAddress[]::new));
                }
                message.setSubject(objet, StandardCharsets.UTF_8.name());
                corps(message, texte, pieces);
                Date maintenant = new Date();
                message.setSentDate(maintenant);
                if (origine != null) {
                    lierAuFil(message, origine);
                }
                message.saveChanges();
                if (taille(message) > tailleMax) {
                    throw tropGros();
                }

                try (Transport transport = session.getTransport(proprietes.getSmtp().isSsl() ? "smtps" : "smtp")) {
                    transport.connect(proprietes.getSmtp().getHote(), proprietes.getSmtp().getPort(),
                            boite.getAdresse(), connexion.secretDe(boite));
                    transport.sendMessage(message, message.getAllRecipients());
                }
                if (boite.getType() == BoiteMessagerieEntity.Type.PARTAGEE) {
                    log.info("Message envoyé depuis la boîte partagée {} par le compte {} à {} destinataire(s), "
                            + "{} pièce(s)", boite.getAdresse(), connexion.auteur(), a.size() + cc.size(),
                            pieces.size());
                } else {
                    log.info("Message envoyé depuis {} à {} destinataire(s), {} pièce(s)", boite.getAdresse(),
                            a.size() + cc.size(), pieces.size());
                }

                garderUneCopie(store, message);
                if (origine != null) {
                    origine.setFlag(Flags.Flag.ANSWERED, true);
                }
                return new Envoye(message.getMessageID(), maintenant.toInstant());
            } finally {
                ConnexionBoite.fermer(dossierOrigine);
                ConnexionBoite.fermer(dossierTransfert);
            }
        });
    }

    private RequeteInvalideException tropGros() {
        return new RequeteInvalideException("MESSAGE_TROP_GROS", "Le message dépasse "
                + proprietes.getTailleMaxMessageMo() + " Mo une fois ses pièces jointes encodées.");
    }

    private static void corps(MimeMessage message, String texte, List<LectureMime.Fichier> pieces)
            throws MessagingException {
        if (pieces.isEmpty()) {
            message.setText(texte, StandardCharsets.UTF_8.name());
            return;
        }
        MimeMultipart mixte = new MimeMultipart("mixed");
        MimeBodyPart partieTexte = new MimeBodyPart();
        partieTexte.setText(texte, StandardCharsets.UTF_8.name());
        mixte.addBodyPart(partieTexte);
        for (LectureMime.Fichier f : pieces) {
            MimeBodyPart partie = new MimeBodyPart();
            String type = f.type() == null || f.type().isBlank() ? "application/octet-stream" : f.type();
            partie.setDataHandler(new DataHandler(new ByteArrayDataSource(f.contenu(), type)));
            partie.setFileName(f.nom());
            partie.setDisposition(MimeBodyPart.ATTACHMENT);
            mixte.addBodyPart(partie);
        }
        message.setContent(mixte);
    }

    private static long taille(MimeMessage message) throws MessagingException, IOException {
        long[] compte = {0};
        message.writeTo(new OutputStream() {
            @Override
            public void write(int b) {
                compte[0]++;
            }

            @Override
            public void write(byte[] b, int debut, int longueur) {
                compte[0] += longueur;
            }
        });
        return compte[0];
    }

    private void lierAuFil(MimeMessage message, Message origine) throws MessagingException {
        String[] id = origine.getHeader("Message-ID");
        if (id == null || id.length == 0) {
            return;
        }
        message.setHeader("In-Reply-To", id[0]);
        String[] references = origine.getHeader("References");
        String fil = (references != null && references.length > 0 ? references[0].strip() + " " : "") + id[0];
        message.setHeader("References", fil);
    }

    private void garderUneCopie(Store store, MimeMessage message) {
        try {
            Folder envoyes = connexion.parRole(store, Role.ENVOYES);
            if (!envoyes.exists()) {
                envoyes.create(Folder.HOLDS_MESSAGES);
            }
            message.setFlag(Flags.Flag.SEEN, true);
            envoyes.appendMessages(new Message[]{message});
        } catch (MessagingException e) {
            // Le message est parti : on ne le signale pas comme un échec.
            log.warn("Copie du message envoyé non gardée : {}", e.getMessage());
        }
    }

    private InternetAddress expediteur(BoiteMessagerieEntity boite) throws MessagingException {
        try {
            return new InternetAddress(boite.getAdresse(), boite.getNomAffiche(), StandardCharsets.UTF_8.name());
        } catch (UnsupportedEncodingException e) {
            return new InternetAddress(boite.getAdresse());
        }
    }

    private static List<InternetAddress> destinataires(List<String> brutes, String champ) {
        if (brutes == null) {
            return List.of();
        }
        Set<String> vues = new LinkedHashSet<>();
        List<InternetAddress> adresses = new ArrayList<>();
        for (String brute : brutes) {
            if (brute == null || brute.isBlank()) {
                continue;
            }
            try {
                InternetAddress adresse = new InternetAddress(brute.strip(), true);
                adresse.validate();
                if (vues.add(adresse.getAddress().toLowerCase(Locale.ROOT))) {
                    adresses.add(adresse);
                }
            } catch (AddressException e) {
                throw new RequeteInvalideException("ADRESSE_INVALIDE", "Adresse invalide : " + brute.strip(),
                        Map.<String, Object>of("champ", champ, "adresse", brute.strip()));
            }
        }
        return adresses;
    }

    // ---- Outils ---------------------------------------------------------------------------------------------

    private static List<Apercu> apercus(Folder f, String dossier, Message[] lot) throws MessagingException {
        if (lot.length == 0) {
            return List.of();
        }
        FetchProfile profil = new FetchProfile();
        profil.add(FetchProfile.Item.ENVELOPE);
        profil.add(FetchProfile.Item.FLAGS);
        profil.add(FetchProfile.Item.CONTENT_INFO);
        profil.add(FetchProfile.Item.SIZE);
        profil.add(UIDFolder.FetchProfileItem.UID);
        f.fetch(lot, profil);
        UIDFolder uids = (UIDFolder) f;
        List<Apercu> apercus = new ArrayList<>(lot.length);
        for (Message m : lot) {
            apercus.add(new Apercu(dossier, uids.getUID(m), LectureMime.adresses(m.getFrom()),
                    LectureMime.adresses(m.getRecipients(Message.RecipientType.TO)), m.getSubject(), date(m),
                    m.isSet(Flags.Flag.SEEN), m.isSet(Flags.Flag.ANSWERED), m.isMimeType("multipart/mixed"),
                    m.getSize(), ClassementMail.classe(m)));
        }
        return apercus;
    }

    private static long[] uids(Selection selection) {
        if (selection == null || selection.uids() == null || selection.uids().isEmpty()) {
            throw new RequeteInvalideException("SELECTION_VIDE", "Aucun message choisi.");
        }
        if (selection.uids().size() > UIDS_MAX) {
            throw new RequeteInvalideException("SELECTION_TROP_GRANDE",
                    "Pas plus de " + UIDS_MAX + " messages à la fois.");
        }
        return selection.uids().stream().filter(Objects::nonNull).mapToLong(Long::longValue).toArray();
    }

    private static Message[] existants(Folder f, long[] uids) throws MessagingException {
        return Arrays.stream(((UIDFolder) f).getMessagesByUID(uids))
                .filter(m -> m != null && !m.isExpunged())
                .toArray(Message[]::new);
    }

    private static Instant date(Message m) throws MessagingException {
        Date d = m.getReceivedDate() != null ? m.getReceivedDate() : m.getSentDate();
        return d == null ? null : d.toInstant();
    }
}
