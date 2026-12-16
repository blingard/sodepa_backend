package com.sodepa.erp.messagerie.application;

import com.sodepa.erp.messagerie.config.MessagerieProperties;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieEntity;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieRepository;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.share.erreurs.ServiceIndisponibleException;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.Folder;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;
import jakarta.mail.Session;
import jakarta.mail.Store;
import jakarta.mail.UIDFolder;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.angus.mail.imap.IMAPFolder;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.Properties;
import java.util.UUID;

/**
 * Ouvre sur le serveur de mail une boîte de la personne connectée : la sienne,
 * ou une boîte partagée d'un poste qu'elle occupe aujourd'hui.
 *
 * <p>Une requête peut désigner une boîte partagée, jamais l'ouvrir sans droit :
 * l'accès se vérifie ici, à chaque appel, contre les affectations du jour. La
 * boîte personnelle est toujours celle du compte du jeton. Le mot de passe
 * d'application est déchiffré le temps de la connexion et ne quitte jamais le
 * backend.</p>
 *
 * <p>Un dossier se désigne par son nom IMAP, ou par un {@link Role} : le
 * dossier des envoyés, de la corbeille, etc., quel que soit son nom sur le
 * serveur (marqué {@code \Sent}, {@code \Trash}… selon la RFC 6154).</p>
 */
@Slf4j
@Component
public class ConnexionBoite {

    /** Les dossiers que tout client de messagerie connaît, désignables par leur rôle. */
    public enum Role {
        RECEPTION("INBOX", null),
        BROUILLONS("Drafts", "\\Drafts"),
        ENVOYES("Sent", "\\Sent"),
        ARCHIVES("Archive", "\\Archive"),
        INDESIRABLES("Junk", "\\Junk"),
        CORBEILLE("Trash", "\\Trash");

        final String nomParDefaut;
        final String attribut;

        Role(String nomParDefaut, String attribut) {
            this.nomParDefaut = nomParDefaut;
            this.attribut = attribut;
        }

        public static Optional<Role> de(String dossier) {
            if (dossier == null) {
                return Optional.empty();
            }
            for (Role r : values()) {
                if (r.name().equals(dossier)) {
                    return Optional.of(r);
                }
            }
            return Optional.empty();
        }
    }

    @FunctionalInterface
    public interface Operation<T> {
        T executer(Store store) throws MessagingException, IOException;
    }

    private final BoiteMessagerieRepository boites;
    private final ChiffrementSecrets chiffrement;
    private final MessagerieProperties proprietes;
    private final UtilsService utilsService;
    private final PostesDuCompte postesDuCompte;

    public ConnexionBoite(BoiteMessagerieRepository boites, ChiffrementSecrets chiffrement,
                          MessagerieProperties proprietes, UtilsService utilsService,
                          PostesDuCompte postesDuCompte) {
        this.boites = boites;
        this.chiffrement = chiffrement;
        this.proprietes = proprietes;
        this.utilsService = utilsService;
        this.postesDuCompte = postesDuCompte;
    }

    // ---- La boîte ---------------------------------------------------------------------------------------------

    /** Ma boîte, si j'en ai une (ouverte ou non). */
    public Optional<BoiteMessagerieEntity> trouverMaBoite() {
        return boites.findByUtilisateurId(utilisateurConnecte());
    }

    /** Ma boîte ouverte, sinon une erreur claire. */
    public BoiteMessagerieEntity maBoite() {
        BoiteMessagerieEntity boite = trouverMaBoite()
                .orElseThrow(() -> new RessourceIntrouvableException("Vous n'avez pas de boîte de messagerie."));
        if (boite.getStatut() != BoiteMessagerieEntity.Statut.ACTIVE) {
            throw new ServiceIndisponibleException("MESSAGERIE_BOITE_INACTIVE",
                    "Votre boîte de messagerie n'est pas encore ouverte.");
        }
        return boite;
    }

    /**
     * La boîte désignée, ouverte : la mienne sans identifiant, sinon une boîte
     * partagée d'un poste que j'occupe aujourd'hui. Une boîte qui ne m'est pas
     * ouverte est « introuvable » : la réponse ne dit pas qu'elle existe.
     */
    public BoiteMessagerieEntity boite(UUID id) {
        if (id == null) {
            return maBoite();
        }
        UUID moi = utilisateurConnecte();
        BoiteMessagerieEntity boite = boites.findById(id)
                .filter(b -> moi.equals(b.getUtilisateurId()) || ouverteAuxPostes(b, postesDuCompte.occupes(moi)))
                .orElseThrow(() -> new RessourceIntrouvableException("Boîte de messagerie introuvable."));
        if (boite.getStatut() != BoiteMessagerieEntity.Statut.ACTIVE) {
            throw new ServiceIndisponibleException("MESSAGERIE_BOITE_INACTIVE",
                    "Cette boîte de messagerie n'est pas ouverte.");
        }
        return boite;
    }

    /** Les boîtes que j'ouvre aujourd'hui : la mienne d'abord, puis les partagées de mes postes. */
    public List<BoiteMessagerieEntity> mesBoites() {
        return boitesDe(utilisateurConnecte());
    }

    /** Les boîtes que ce compte ouvre aujourd'hui, pour la veille des arrivées. */
    List<BoiteMessagerieEntity> boitesDe(UUID compte) {
        List<BoiteMessagerieEntity> liste = new ArrayList<>();
        boites.findByUtilisateurId(compte).ifPresent(liste::add);
        Set<UUID> postes = postesDuCompte.occupes(compte);
        if (!postes.isEmpty()) {
            liste.addAll(boites.findPartageesDesPostes(postes));
        }
        return liste;
    }

    private static boolean ouverteAuxPostes(BoiteMessagerieEntity boite, Set<UUID> postes) {
        return boite.getType() == BoiteMessagerieEntity.Type.PARTAGEE
                && boite.getPostes().stream().anyMatch(postes::contains);
    }

    /** Identifiant du compte connecté : l'auteur réel d'un envoi depuis une boîte partagée. */
    public UUID auteur() {
        return utilisateurConnecte();
    }

    /**
     * Exécute une opération sur la boîte ouverte en IMAP, puis la referme.
     * Les erreurs du serveur deviennent des réponses claires, sans détail
     * technique ni secret.
     */
    public <T> T avecBoite(BoiteMessagerieEntity boite, Operation<T> operation) {
        Session session = session(boite);
        try (Store store = session.getStore(proprietes.getImap().isSsl() ? "imaps" : "imap")) {
            store.connect(proprietes.getImap().getHote(), proprietes.getImap().getPort(), boite.getAdresse(),
                    secretDe(boite));
            return operation.executer(store);
        } catch (AuthenticationFailedException e) {
            log.warn("Ouverture de la boîte {} refusée par le serveur : {}", boite.getAdresse(), e.getMessage());
            throw new ServiceIndisponibleException("MESSAGERIE_ACCES_REFUSE",
                    "Le serveur de mail refuse d'ouvrir votre boîte. Prévenez l'administrateur.");
        } catch (SendFailedException e) {
            throw new RequeteInvalideException("DESTINATAIRE_REFUSE",
                    "Le serveur de mail refuse un destinataire : " + e.getMessage());
        } catch (MessagingException | IOException e) {
            log.warn("Messagerie indisponible pour {} : {}", boite.getAdresse(), e.getMessage());
            throw new ServiceIndisponibleException("MESSAGERIE_INDISPONIBLE",
                    "Le serveur de mail ne répond pas. Réessayez dans un instant.");
        }
    }

    /**
     * Ouvre la boîte pour y attendre les arrivées ; à refermer par l'appelant.
     * Le serveur donne signe de vie toutes les deux minutes pendant l'attente :
     * cinq minutes de silence valent une connexion perdue.
     */
    Store ouvrirPourVeille(BoiteMessagerieEntity boite) throws MessagingException {
        Properties p = proprietes(boite);
        p.put("mail.imap.timeout", "300000");
        p.put("mail.imaps.timeout", "300000");
        Store store = Session.getInstance(p).getStore(proprietes.getImap().isSsl() ? "imaps" : "imap");
        store.connect(proprietes.getImap().getHote(), proprietes.getImap().getPort(), boite.getAdresse(),
                chiffrement.dechiffrer(boite.getSecretChiffre()));
        return store;
    }

    /** Mot de passe d'application de la boîte : il ne sort jamais du backend. */
    String secretDe(BoiteMessagerieEntity boite) {
        try {
            return chiffrement.dechiffrer(boite.getSecretChiffre());
        } catch (IllegalStateException e) {
            log.warn("Secret de la boîte {} illisible : {}", boite.getAdresse(), e.getMessage());
            throw new ServiceIndisponibleException("MESSAGERIE_ACCES_REFUSE",
                    "Votre boîte ne peut pas être ouverte. Prévenez l'administrateur.");
        }
    }

    /**
     * Session de lecture : les en-têtes en UTF-8 brut (RFC 6532), que Dovecot
     * renvoie tels quels, sont lus comme tels, pas comme du Latin-1.
     */
    Session session(BoiteMessagerieEntity boite) {
        Properties p = proprietes(boite);
        p.put("mail.mime.allowutf8", "true");
        return Session.getInstance(p);
    }

    /**
     * Session d'envoi : noms, objet et noms de pièces sont encodés selon les
     * RFC 2047 et 2231, que tout client de messagerie sait lire, même sans
     * prise en charge de l'UTF-8 brut.
     */
    Session sessionEnvoi(BoiteMessagerieEntity boite) {
        return Session.getInstance(proprietes(boite));
    }

    /** Délais bornés, TLS selon la configuration. */
    private Properties proprietes(BoiteMessagerieEntity boite) {
        Properties p = new Properties();
        MessagerieProperties.Imap imap = proprietes.getImap();
        MessagerieProperties.Smtp smtp = proprietes.getSmtp();
        for (String protocole : new String[]{"imap", "imaps"}) {
            p.put("mail." + protocole + ".connectiontimeout", "5000");
            p.put("mail." + protocole + ".timeout", "20000");
            p.put("mail." + protocole + ".starttls.enable", String.valueOf(imap.isStarttls()));
            p.put("mail." + protocole + ".starttls.required", String.valueOf(imap.isStarttls()));
            p.put("mail." + protocole + ".ssl.checkserveridentity", "true");
        }
        for (String protocole : new String[]{"smtp", "smtps"}) {
            p.put("mail." + protocole + ".auth", "true");
            p.put("mail." + protocole + ".connectiontimeout", "5000");
            p.put("mail." + protocole + ".timeout", "30000");
            p.put("mail." + protocole + ".starttls.enable", String.valueOf(smtp.isStarttls()));
            p.put("mail." + protocole + ".starttls.required", String.valueOf(smtp.isStarttls()));
            p.put("mail." + protocole + ".ssl.checkserveridentity", "true");
        }
        // Pour l'identifiant des messages : <…@domaine> plutôt que le nom de la machine.
        p.put("mail.from", boite.getAdresse());
        p.put("mail.host", proprietes.getDomaine());
        return p;
    }

    // ---- Dossiers ---------------------------------------------------------------------------------------------

    /** Ouvre un dossier désigné par son rôle ou son nom ; les dossiers de rôle manquants sont créés. */
    public Folder ouvrir(Store store, String dossier, int mode) throws MessagingException {
        Folder f = dossier(store, dossier);
        if (!f.exists()) {
            if (Role.de(dossier).isPresent()) {
                f.create(Folder.HOLDS_MESSAGES);
            } else {
                throw new RessourceIntrouvableException("Dossier introuvable : " + dossier);
            }
        }
        f.open(mode);
        return f;
    }

    /** Le dossier, sans l'ouvrir ni le créer. */
    public Folder dossier(Store store, String dossier) throws MessagingException {
        if (dossier == null || dossier.isBlank()) {
            return store.getFolder(Role.RECEPTION.nomParDefaut);
        }
        Optional<Role> role = Role.de(dossier);
        return role.isPresent() ? parRole(store, role.get()) : store.getFolder(dossier);
    }

    /** Le dossier marqué de ce rôle sur le serveur, sinon celui du nom d'usage. */
    public Folder parRole(Store store, Role role) throws MessagingException {
        if (role == Role.RECEPTION) {
            return store.getFolder(role.nomParDefaut);
        }
        for (Folder f : store.getDefaultFolder().list("*")) {
            if (role(f) == role) {
                return f;
            }
        }
        return store.getFolder(role.nomParDefaut);
    }

    /** Le rôle d'un dossier, d'après ses attributs ou, à défaut, son nom d'usage. */
    public static Role role(Folder f) throws MessagingException {
        if ("INBOX".equalsIgnoreCase(f.getFullName())) {
            return Role.RECEPTION;
        }
        if (f instanceof IMAPFolder imap) {
            for (String attribut : imap.getAttributes()) {
                for (Role r : Role.values()) {
                    if (r.attribut != null && r.attribut.equalsIgnoreCase(attribut)) {
                        return r;
                    }
                }
            }
        }
        for (Role r : Role.values()) {
            if (r.nomParDefaut.equalsIgnoreCase(f.getFullName())) {
                return r;
            }
        }
        return null;
    }

    /** Ce que l'API renvoie pour désigner un dossier : son rôle s'il en a un, sinon son nom. */
    public static String identifiant(Folder f) throws MessagingException {
        Role r = role(f);
        return r != null ? r.name() : f.getFullName();
    }

    /** {@code \Noselect} : un dossier qui ne contient que des dossiers. */
    public static boolean selectionnable(Folder f) throws MessagingException {
        if (f instanceof IMAPFolder imap) {
            for (String attribut : imap.getAttributes()) {
                String a = attribut.toLowerCase(Locale.ROOT);
                if (a.equals("\\noselect") || a.equals("\\nonexistent")) {
                    return false;
                }
            }
        }
        return (f.getType() & Folder.HOLDS_MESSAGES) != 0;
    }

    public static Message parUid(Folder f, long uid) throws MessagingException {
        Message m = ((UIDFolder) f).getMessageByUID(uid);
        if (m == null || m.isExpunged()) {
            throw new RessourceIntrouvableException("Message introuvable : il a peut-être été supprimé.");
        }
        return m;
    }

    /** Déplace des messages : MOVE (RFC 6851) si le serveur le connaît, sinon copie puis effacement. */
    public static void deplacer(Folder source, Message[] messages, Folder cible) throws MessagingException {
        if (source instanceof IMAPFolder imap && capacite(source, "MOVE")) {
            imap.moveMessages(messages, cible);
            return;
        }
        source.copyMessages(messages, cible);
        effacer(source, messages);
    }

    /** Efface pour de bon ces messages-là seulement (UID EXPUNGE), pas les autres marqués supprimés. */
    public static void effacer(Folder source, Message[] messages) throws MessagingException {
        source.setFlags(messages, new jakarta.mail.Flags(jakarta.mail.Flags.Flag.DELETED), true);
        if (source instanceof IMAPFolder imap && capacite(source, "UIDPLUS")) {
            imap.expunge(messages);
        } else {
            source.expunge();
        }
    }

    private static boolean capacite(Folder f, String capacite) throws MessagingException {
        return f.getStore() instanceof org.eclipse.angus.mail.imap.IMAPStore s && s.hasCapability(capacite);
    }

    public static void fermer(Folder f) {
        try {
            if (f != null && f.isOpen()) {
                f.close(false);
            }
        } catch (MessagingException e) {
            log.debug("Fermeture du dossier {} : {}", f.getFullName(), e.getMessage());
        }
    }

    private UUID utilisateurConnecte() {
        UserData donnees = utilsService.getCurrentUserData();
        String brut = donnees != null ? donnees.userId() : null;
        try {
            return UUID.fromString(brut == null ? "" : brut.trim());
        } catch (IllegalArgumentException e) {
            throw new AccesRefuseException("Utilisateur non authentifié.");
        }
    }
}
