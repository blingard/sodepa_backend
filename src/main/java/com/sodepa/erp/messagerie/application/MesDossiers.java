package com.sodepa.erp.messagerie.application;

import com.sodepa.erp.messagerie.application.ConnexionBoite.Role;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import jakarta.mail.Folder;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Store;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Les dossiers de ma boîte : ceux que tout client connaît (réception,
 * envoyés, corbeille…) et les miens, que je crée, renomme et supprime.
 *
 * <p>Mes dossiers sont tous au premier niveau. Un dossier supprimé envoie ses
 * messages à la corbeille : rien ne se perd d'un clic.</p>
 */
@Slf4j
@Service
public class MesDossiers {

    static final int LONGUEUR_MAX = 64;
    /** Ni séparateur de hiérarchie, ni joker IMAP, ni caractère de contrôle. */
    private static final Pattern NOM_INTERDIT = Pattern.compile("[/\\\\.%*\"\\p{Cntrl}]");

    private final ConnexionBoite connexion;

    public MesDossiers(ConnexionBoite connexion) {
        this.connexion = connexion;
    }

    /**
     * Un dossier. {@code id} le désigne dans l'API : son rôle s'il en a un
     * (RECEPTION, ENVOYES…), sinon son nom ; {@code role} est nul pour les miens.
     */
    public record Dossier(String id, String nom, String role, int total, int nonLus) {
    }

    /** Les dossiers de rôle d'abord, dans l'ordre d'usage ; puis les miens, par nom. */
    public List<Dossier> lister(UUID boite) {
        return connexion.avecBoite(connexion.boite(boite), store -> {
            List<Dossier> dossiers = new ArrayList<>();
            for (Folder f : store.getDefaultFolder().list("*")) {
                if (!ConnexionBoite.selectionnable(f)) {
                    continue;
                }
                Role r = ConnexionBoite.role(f);
                dossiers.add(new Dossier(ConnexionBoite.identifiant(f), f.getFullName(), r == null ? null : r.name(),
                        Math.max(0, f.getMessageCount()), Math.max(0, f.getUnreadMessageCount())));
            }
            dossiers.sort(Comparator
                    .comparingInt((Dossier d) -> d.role() == null ? Role.values().length : Role.valueOf(d.role()).ordinal())
                    .thenComparing(d -> d.nom().toLowerCase(Locale.ROOT)));
            return dossiers;
        });
    }

    public Dossier creer(UUID boite, String nom) {
        String propre = nomValable(nom);
        return connexion.avecBoite(connexion.boite(boite), store -> {
            Folder f = store.getFolder(propre);
            if (f.exists() || estReserve(store, propre)) {
                throw new ConflitMetierException("DOSSIER_EXISTANT", "Un dossier porte déjà ce nom.");
            }
            if (!f.create(Folder.HOLDS_MESSAGES)) {
                throw new ConflitMetierException("DOSSIER_REFUSE", "Le serveur de mail refuse ce dossier.");
            }
            f.setSubscribed(true);
            return new Dossier(propre, propre, null, 0, 0);
        });
    }

    public Dossier renommer(UUID boite, String ancien, String nouveau) {
        String propre = nomValable(nouveau);
        return connexion.avecBoite(connexion.boite(boite), store -> {
            Folder f = monDossier(store, ancien);
            Folder cible = store.getFolder(propre);
            if (cible.exists() || estReserve(store, propre)) {
                throw new ConflitMetierException("DOSSIER_EXISTANT", "Un dossier porte déjà ce nom.");
            }
            if (!f.renameTo(cible)) {
                throw new ConflitMetierException("DOSSIER_REFUSE", "Le serveur de mail refuse ce nom.");
            }
            cible.setSubscribed(true);
            return new Dossier(propre, propre, null, Math.max(0, cible.getMessageCount()),
                    Math.max(0, cible.getUnreadMessageCount()));
        });
    }

    /** Supprime un de mes dossiers ; ses messages passent d'abord à la corbeille. */
    public void supprimer(UUID boite, String nom) {
        connexion.avecBoite(connexion.boite(boite), store -> {
            Folder f = monDossier(store, nom);
            int deplaces = Math.max(0, f.getMessageCount());
            if (deplaces > 0) {
                f.open(Folder.READ_WRITE);
                try {
                    Folder corbeille = connexion.parRole(store, Role.CORBEILLE);
                    if (!corbeille.exists()) {
                        corbeille.create(Folder.HOLDS_MESSAGES);
                    }
                    ConnexionBoite.deplacer(f, f.getMessages(), corbeille);
                } finally {
                    ConnexionBoite.fermer(f);
                }
            }
            f.setSubscribed(false);
            if (!f.delete(false)) {
                throw new ConflitMetierException("DOSSIER_REFUSE", "Le serveur de mail refuse de supprimer ce dossier.");
            }
            log.info("Dossier supprimé, {} message(s) passé(s) à la corbeille", deplaces);
            return null;
        });
    }

    /** Un dossier à moi : il existe et n'a pas de rôle (réception, corbeille… ne se touchent pas). */
    private Folder monDossier(Store store, String nom) throws MessagingException {
        if (nom == null || nom.isBlank() || Role.de(nom).isPresent()) {
            throw new RequeteInvalideException("DOSSIER_PROTEGE", "Ce dossier ne peut être ni renommé ni supprimé.");
        }
        Folder f = store.getFolder(nom);
        if (!f.exists()) {
            throw new RessourceIntrouvableException("Dossier introuvable : " + nom);
        }
        if (ConnexionBoite.role(f) != null) {
            throw new RequeteInvalideException("DOSSIER_PROTEGE", "Ce dossier ne peut être ni renommé ni supprimé.");
        }
        return f;
    }

    /** Les noms d'usage des dossiers de rôle restent réservés, même absents du serveur. */
    private boolean estReserve(Store store, String nom) throws MessagingException {
        for (Role r : Role.values()) {
            if (r.nomParDefaut.equalsIgnoreCase(nom) || r.name().equalsIgnoreCase(nom)
                    || connexion.parRole(store, r).getFullName().equalsIgnoreCase(nom)) {
                return true;
            }
        }
        return false;
    }

    static String nomValable(String nom) {
        String propre = nom == null ? "" : nom.strip();
        if (propre.isEmpty() || propre.length() > LONGUEUR_MAX) {
            throw new RequeteInvalideException("NOM_DOSSIER_INVALIDE",
                    "Le nom d'un dossier compte de 1 à " + LONGUEUR_MAX + " caractères.");
        }
        if (NOM_INTERDIT.matcher(propre).find()) {
            throw new RequeteInvalideException("NOM_DOSSIER_INVALIDE",
                    "Le nom d'un dossier ne peut contenir ni / ni \\ ni . ni % ni * ni guillemet.");
        }
        return propre;
    }
}
