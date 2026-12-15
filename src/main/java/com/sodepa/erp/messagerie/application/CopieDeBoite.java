package com.sodepa.erp.messagerie.application;

import com.sodepa.erp.messagerie.application.ConnexionBoite.Role;
import jakarta.mail.FetchProfile;
import jakarta.mail.Folder;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Store;
import jakarta.mail.UIDFolder;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Copie, d'une boîte à une autre, toute la boîte ou un dossier avec ses
 * sous-dossiers, sous un dossier racine de la boîte d'arrivée.
 *
 * <p>La copie avance par lots et se reprend : l'avancement (dossier en cours,
 * dernier numéro copié) est rendu après chaque lot, pour être gardé en base.
 * Les dossiers sont parcourus par ordre de nom, et les messages par numéro
 * croissant : la boîte de départ ne reçoit plus rien pendant la copie, l'ordre
 * ne change pas d'un passage à l'autre. Un message copié juste avant une
 * coupure peut l'être une seconde fois à la reprise, jamais être perdu.</p>
 *
 * <p>Les messages gardent leurs drapeaux (lu, répondu…) et leur date de
 * réception.</p>
 */
public final class CopieDeBoite {

    /** Messages copiés par envoi au serveur. */
    static final int LOT = 20;

    /** Noms d'arrivée des dossiers à rôle, quand toute une boîte est copiée. */
    private static final Map<Role, String> NOMS = Map.of(
            Role.RECEPTION, "Réception",
            Role.BROUILLONS, "Brouillons",
            Role.ENVOYES, "Envoyés",
            Role.ARCHIVES, "Archives",
            Role.INDESIRABLES, "Indésirables",
            Role.CORBEILLE, "Corbeille");

    /** Où en est une copie : rien de copié tant que {@code dossier} est vide. */
    public record Avancement(String dossier, long dernierUid, int copies) {
        public static final Avancement DEBUT = new Avancement(null, 0, 0);
    }

    private CopieDeBoite() {
    }

    /**
     * Copie au plus {@code budget} messages, à partir de l'avancement donné.
     *
     * @param racineSource dossier à copier avec ses sous-dossiers ; {@code null} pour toute la boîte
     * @param racineCible  dossier de la boîte d'arrivée qui reçoit la copie (créé au besoin)
     * @param apresLot     reçoit l'avancement après chaque lot, à garder
     * @return vrai si tout est copié
     */
    public static boolean copier(Store source, String racineSource, Store cible, String racineCible,
                                 Avancement depart, int budget, Consumer<Avancement> apresLot)
            throws MessagingException {
        List<Folder> dossiers = dossiersACopier(source, racineSource);
        Avancement a = depart == null ? Avancement.DEBUT : depart;
        int restant = budget;
        for (Folder f : dossiers) {
            String nom = f.getFullName();
            if (a.dossier() != null && nom.compareTo(a.dossier()) < 0) {
                continue;
            }
            long apres = nom.equals(a.dossier()) ? a.dernierUid() : 0;
            if (!nom.equals(a.dossier())) {
                a = new Avancement(nom, 0, a.copies());
            }
            Folder arrivee = dossierArrivee(cible, racineCible, f, racineSource);
            f.open(Folder.READ_ONLY);
            try {
                UIDFolder uids = (UIDFolder) f;
                Message[] aCopier = uids.getMessagesByUID(apres + 1, UIDFolder.LASTUID);
                // Un serveur rend le dernier message même si son numéro est inférieur à la borne.
                List<Message> liste = new ArrayList<>();
                for (Message m : aCopier) {
                    if (m != null && uids.getUID(m) > apres) {
                        liste.add(m);
                    }
                }
                int i = 0;
                while (i < liste.size()) {
                    if (restant <= 0) {
                        return false;
                    }
                    int taille = Math.min(LOT, Math.min(restant, liste.size() - i));
                    List<Message> lot = liste.subList(i, i + taille);
                    arrivee.appendMessages(lot.toArray(Message[]::new));
                    a = new Avancement(nom, uids.getUID(lot.getLast()), a.copies() + taille);
                    restant -= taille;
                    i += taille;
                    apresLot.accept(a);
                }
            } finally {
                ConnexionBoite.fermer(f);
            }
        }
        return true;
    }

    /**
     * Taille en octets des messages de la boîte, ou d'un dossier avec ses
     * sous-dossiers : ce que la copie ajoutera à la boîte d'arrivée.
     *
     * @param racine dossier mesuré avec ses sous-dossiers ; {@code null} pour toute la boîte
     */
    public static long taille(Store store, String racine) throws MessagingException {
        long total = 0;
        for (Folder f : dossiersACopier(store, racine)) {
            f.open(Folder.READ_ONLY);
            try {
                Message[] messages = f.getMessages();
                FetchProfile profil = new FetchProfile();
                profil.add(FetchProfile.Item.SIZE);
                f.fetch(messages, profil);
                for (Message m : messages) {
                    total += Math.max(0, m.getSize());
                }
            } finally {
                ConnexionBoite.fermer(f);
            }
        }
        return total;
    }

    /** Les dossiers à copier, triés par nom ; ceux qui ne contiennent que des sous-dossiers sont sautés. */
    static List<Folder> dossiersACopier(Store source, String racineSource) throws MessagingException {
        List<Folder> tous = new ArrayList<>();
        if (racineSource == null) {
            tous.addAll(Arrays.asList(source.getDefaultFolder().list("*")));
        } else {
            Folder racine = source.getFolder(racineSource);
            if (!racine.exists()) {
                return List.of();
            }
            tous.add(racine);
            tous.addAll(Arrays.asList(racine.list("*")));
        }
        List<Folder> retenus = new ArrayList<>();
        for (Folder f : tous) {
            if ((f.getType() & Folder.HOLDS_MESSAGES) != 0 && ConnexionBoite.selectionnable(f)) {
                retenus.add(f);
            }
        }
        retenus.sort(Comparator.comparing(Folder::getFullName));
        return retenus;
    }

    /** Le dossier d'arrivée d'un dossier copié, créé avec ses parents s'il manque. */
    private static Folder dossierArrivee(Store cible, String racineCible, Folder origine, String racineSource)
            throws MessagingException {
        char sepSource = origine.getSeparator();
        char sepCible = cible.getDefaultFolder().getSeparator();
        List<String> parties = new ArrayList<>();
        parties.add(racineCible);
        if (racineSource == null) {
            String[] chemin = origine.getFullName().split(java.util.regex.Pattern.quote(String.valueOf(sepSource)));
            Role role = ConnexionBoite.role(origine);
            if (chemin.length == 1 && role != null) {
                chemin[0] = NOMS.get(role);
            }
            parties.addAll(Arrays.asList(chemin));
        } else if (!origine.getFullName().equals(racineSource)) {
            String relatif = origine.getFullName().substring(racineSource.length() + 1);
            parties.addAll(Arrays.asList(relatif.split(java.util.regex.Pattern.quote(String.valueOf(sepSource)))));
        }
        String nom = String.join(String.valueOf(sepCible), parties);
        Folder arrivee = cible.getFolder(nom);
        if (!arrivee.exists()) {
            creerAvecParents(cible, parties, sepCible);
            arrivee.setSubscribed(true);
        }
        return arrivee;
    }

    private static void creerAvecParents(Store cible, List<String> parties, char sep) throws MessagingException {
        StringBuilder chemin = new StringBuilder();
        for (String partie : parties) {
            if (!chemin.isEmpty()) {
                chemin.append(sep);
            }
            chemin.append(partie);
            Folder f = cible.getFolder(chemin.toString());
            if (!f.exists() && !f.create(Folder.HOLDS_MESSAGES | Folder.HOLDS_FOLDERS)) {
                throw new MessagingException("Création impossible du dossier " + chemin);
            }
        }
    }

    /** Supprime un dossier et ses sous-dossiers, une fois sa copie faite ailleurs. */
    public static void supprimerArborescence(Store store, String racine) throws MessagingException {
        Folder f = store.getFolder(racine);
        if (f.exists()) {
            f.setSubscribed(false);
            f.delete(true);
        }
    }
}
