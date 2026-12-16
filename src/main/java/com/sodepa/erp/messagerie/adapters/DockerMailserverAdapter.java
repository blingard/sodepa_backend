package com.sodepa.erp.messagerie.adapters;

import com.sodepa.erp.messagerie.config.MessagerieProperties;
import com.sodepa.erp.messagerie.spi.ServeurMessageriePort;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.codec.digest.Sha2Crypt;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * docker-mailserver, pour les essais locaux : il n'a pas d'API, mais relit de
 * lui-même les fichiers de son dossier de configuration, que l'ERP partage
 * avec son conteneur.
 *
 * <ul>
 *   <li>{@code postfix-accounts.cf} : une ligne {@code adresse|{SHA512-CRYPT}empreinte}
 *       par boîte ouverte ;</li>
 *   <li>{@code dovecot-quotas.cf} : une ligne {@code adresse:quotaM} ;</li>
 *   <li>{@code postfix-virtual.cf} : une ligne {@code adresse destinataire,…} par
 *       redirection ; les lignes que l'ERP n'a pas écrites sont gardées ;</li>
 *   <li>{@code erp-boites-fermees.cf} : propre à l'ERP, ignoré du serveur, il
 *       garde l'empreinte des boîtes fermées pour les rouvrir telles
 *       quelles. Une boîte fermée n'a plus de compte : elle ne reçoit plus et
 *       n'accepte plus de connexion, mais ses mails restent sur le disque.</li>
 * </ul>
 *
 * <p>Le serveur ne garde que l'empreinte du mot de passe, jamais le mot de
 * passe lui-même. Chaque fichier est réécrit en entier puis remplacé d'un
 * coup, pour que le serveur ne lise jamais un fichier à moitié écrit.</p>
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "sodepa.messagerie", name = "serveur", havingValue = "docker-mailserver")
public class DockerMailserverAdapter implements ServeurMessageriePort {

    static final String COMPTES = "postfix-accounts.cf";
    static final String QUOTAS = "dovecot-quotas.cf";
    static final String REDIRECTIONS = "postfix-virtual.cf";
    static final String FERMEES = "erp-boites-fermees.cf";
    /** 10 essais espacés de 50 ms de plus à chaque fois : un peu moins de 3 s en tout. */
    private static final int ESSAIS_REMPLACEMENT = 10;

    private final Path dossier;

    public DockerMailserverAdapter(MessagerieProperties proprietes) {
        this.dossier = Path.of(proprietes.getDockerMailserver().getDossierConfig()).toAbsolutePath();
    }

    @Override
    public String nom() {
        return "docker-mailserver";
    }

    @Override
    public synchronized void creerBoite(String adresse, String nomAffiche, int quotaMo, String motDePasse) {
        String cle = normaliser(adresse);
        Map<String, String> fermees = lire(FERMEES, '|');
        fermees.remove(cle);
        Map<String, String> comptes = lire(COMPTES, '|');
        comptes.put(cle, empreinte(motDePasse));
        Map<String, String> quotas = lire(QUOTAS, ':');
        quotas.put(cle, quotaMo + "M");
        // Le quota d'abord : le compte apparaît avec sa taille déjà fixée.
        ecrire(QUOTAS, quotas, ':');
        ecrire(FERMEES, fermees, '|');
        ecrire(COMPTES, comptes, '|');
        log.info("Boîte {} créée ou mise à jour sur docker-mailserver", cle);
    }

    @Override
    public synchronized void changerMotDePasse(String adresse, String motDePasse) {
        String cle = normaliser(adresse);
        Map<String, String> comptes = lire(COMPTES, '|');
        if (comptes.containsKey(cle)) {
            comptes.put(cle, empreinte(motDePasse));
            ecrire(COMPTES, comptes, '|');
            return;
        }
        Map<String, String> fermees = lire(FERMEES, '|');
        if (!fermees.containsKey(cle)) {
            throw new ServeurMessagerieException("Boîte inconnue du serveur de mail : " + cle);
        }
        fermees.put(cle, empreinte(motDePasse));
        ecrire(FERMEES, fermees, '|');
    }

    @Override
    public synchronized void activer(String adresse, boolean active) {
        String cle = normaliser(adresse);
        Map<String, String> comptes = lire(COMPTES, '|');
        Map<String, String> fermees = lire(FERMEES, '|');
        Map<String, String> depart = active ? fermees : comptes;
        Map<String, String> arrivee = active ? comptes : fermees;
        String empreinte = depart.remove(cle);
        if (empreinte == null) {
            if (arrivee.containsKey(cle)) {
                return;
            }
            throw new ServeurMessagerieException("Boîte inconnue du serveur de mail : " + cle);
        }
        arrivee.put(cle, empreinte);
        ecrire(active ? FERMEES : COMPTES, depart, '|');
        ecrire(active ? COMPTES : FERMEES, arrivee, '|');
        log.info("Boîte {} {} sur docker-mailserver", cle, active ? "rouverte" : "fermée");
    }

    @Override
    public synchronized void changerQuota(String adresse, int quotaMo) {
        String cle = normaliser(adresse);
        if (!existe(cle)) {
            throw new ServeurMessagerieException("Boîte inconnue du serveur de mail : " + cle);
        }
        Map<String, String> quotas = lire(QUOTAS, ':');
        if (!(quotaMo + "M").equals(quotas.put(cle, quotaMo + "M"))) {
            ecrire(QUOTAS, quotas, ':');
            log.info("Quota de {} porté à {} Mo sur docker-mailserver", cle, quotaMo);
        }
    }

    @Override
    public synchronized void rediriger(String adresse, List<String> vers) {
        String cle = normaliser(adresse);
        Map<String, String> redirections = lire(REDIRECTIONS, ' ');
        String cibles = vers == null ? "" : String.join(",", vers.stream().map(DockerMailserverAdapter::normaliser)
                .distinct().toList());
        String avant = cibles.isEmpty() ? redirections.remove(cle) : redirections.put(cle, cibles);
        if (cibles.equals(avant == null ? "" : avant.strip())) {
            return;
        }
        ecrire(REDIRECTIONS, redirections, ' ');
        log.info("Courrier de {} {}", cle, cibles.isEmpty() ? "rendu à sa boîte" : "redirigé vers " + cibles);
    }

    @Override
    public synchronized boolean existe(String adresse) {
        String cle = normaliser(adresse);
        return lire(COMPTES, '|').containsKey(cle) || lire(FERMEES, '|').containsKey(cle);
    }

    static String empreinte(String motDePasse) {
        return "{SHA512-CRYPT}" + Sha2Crypt.sha512Crypt(motDePasse.getBytes(StandardCharsets.UTF_8));
    }

    private static String normaliser(String adresse) {
        return adresse.trim().toLowerCase(Locale.ROOT);
    }

    /** Lignes {@code cle<separateur>valeur}, dans l'ordre du fichier ; les autres sont ignorées. */
    private Map<String, String> lire(String fichier, char separateur) {
        Path chemin = dossier.resolve(fichier);
        Map<String, String> lignes = new LinkedHashMap<>();
        if (!Files.exists(chemin)) {
            return lignes;
        }
        try {
            for (String ligne : Files.readAllLines(chemin, StandardCharsets.UTF_8)) {
                String propre = ligne.strip();
                int i = propre.indexOf(separateur);
                if (propre.isEmpty() || propre.startsWith("#") || i <= 0) {
                    continue;
                }
                lignes.put(propre.substring(0, i).toLowerCase(Locale.ROOT), propre.substring(i + 1));
            }
            return lignes;
        } catch (IOException e) {
            throw new ServeurMessagerieException("Lecture impossible de " + chemin, e);
        }
    }

    private void ecrire(String fichier, Map<String, String> lignes, char separateur) {
        List<String> contenu = new ArrayList<>();
        lignes.forEach((cle, valeur) -> contenu.add(cle + separateur + valeur));
        Path chemin = dossier.resolve(fichier);
        Path temporaire = null;
        try {
            Files.createDirectories(dossier);
            temporaire = Files.createTempFile(dossier, "." + fichier, ".tmp");
            // Fins de ligne Unix : le fichier est lu dans un conteneur Linux.
            Files.writeString(temporaire, contenu.isEmpty() ? "" : String.join("\n", contenu) + "\n",
                    StandardCharsets.UTF_8);
            remplacer(temporaire, chemin);
        } catch (IOException e) {
            supprimerSansEchec(temporaire);
            throw new ServeurMessagerieException("Écriture impossible de " + chemin, e);
        }
    }

    /**
     * Remplace le fichier d'un coup. Sous Windows, le remplacement est refusé
     * tant qu'un autre processus lit le fichier — le serveur de mail, qui
     * surveille son dossier, ou un antivirus : on réessaie quelques instants.
     */
    private static void remplacer(Path temporaire, Path chemin) throws IOException {
        for (int essai = 1; ; essai++) {
            try {
                try {
                    Files.move(temporaire, chemin, StandardCopyOption.REPLACE_EXISTING,
                            StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(temporaire, chemin, StandardCopyOption.REPLACE_EXISTING);
                }
                return;
            } catch (FileSystemException e) {
                if (essai >= ESSAIS_REMPLACEMENT) {
                    throw e;
                }
                attendre(50L * essai);
            }
        }
    }

    private static void attendre(long millisecondes) throws IOException {
        try {
            Thread.sleep(millisecondes);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Écriture interrompue", e);
        }
    }

    private static void supprimerSansEchec(Path fichier) {
        if (fichier == null) {
            return;
        }
        try {
            Files.deleteIfExists(fichier);
        } catch (IOException e) {
            log.warn("Fichier temporaire {} non supprimé : {}", fichier, e.getMessage());
        }
    }
}
