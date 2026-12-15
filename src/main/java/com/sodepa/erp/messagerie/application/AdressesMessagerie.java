package com.sodepa.erp.messagerie.application;

import com.sodepa.erp.messagerie.config.MessagerieProperties;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieRepository;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Adresses professionnelles : {@code prenom.nom@domaine}, sans accents ni
 * espaces. « Jean-Paul Élla » donne {@code jean-paul.ella} ; un homonyme
 * reçoit un numéro : {@code jean-paul.ella2}, puis {@code jean-paul.ella3}.
 * Une adresse n'est jamais donnée deux fois, ni à un compte ni à une boîte.
 */
@Service
@RequiredArgsConstructor
public class AdressesMessagerie {

    private static final Pattern ACCENTS = Pattern.compile("\\p{M}+");
    private static final Pattern INTERDITS = Pattern.compile("[^a-z0-9-]+");
    private static final Pattern TIRETS = Pattern.compile("-{2,}");
    private static final Pattern PARTIE_LOCALE = Pattern.compile("^[a-z0-9]([a-z0-9.-]{0,62}[a-z0-9])?$");
    private static final int LONGUEUR_MAX = 64;

    private final MessagerieProperties proprietes;
    private final UserRepository utilisateurs;
    private final BoiteMessagerieRepository boites;

    public String domaine() {
        return proprietes.getDomaine().trim().toLowerCase(Locale.ROOT);
    }

    /** Première adresse libre pour cette personne. */
    public String proposer(String prenom, String nom) {
        String base = partieLocale(prenom, nom);
        for (int rang = 1; ; rang++) {
            String suffixe = rang == 1 ? "" : String.valueOf(rang);
            String locale = base.length() + suffixe.length() > LONGUEUR_MAX
                    ? base.substring(0, LONGUEUR_MAX - suffixe.length()) + suffixe
                    : base + suffixe;
            String adresse = locale + "@" + domaine();
            if (libre(adresse)) {
                return adresse;
            }
        }
    }

    /**
     * Adresse choisie par l'administrateur à la place de celle proposée : elle
     * doit être sous le domaine de la messagerie, bien formée et libre.
     *
     * @return l'adresse en minuscules
     */
    public String exigerAdresseValable(String adresse) {
        String propre = adresse == null ? "" : adresse.trim().toLowerCase(Locale.ROOT);
        int arobase = propre.lastIndexOf('@');
        if (arobase <= 0 || !propre.substring(arobase + 1).equals(domaine())) {
            throw new ConflitMetierException("ADRESSE_HORS_DOMAINE",
                    "L'adresse professionnelle doit se terminer par @" + domaine() + ".");
        }
        if (!PARTIE_LOCALE.matcher(propre.substring(0, arobase)).matches()) {
            throw new ConflitMetierException("ADRESSE_INVALIDE",
                    "L'adresse professionnelle ne peut contenir que des lettres sans accent, des chiffres, des points et des tirets.");
        }
        if (!libre(propre)) {
            throw new ConflitMetierException("ADRESSE_DEJA_UTILISEE",
                    "Cette adresse professionnelle est déjà attribuée.");
        }
        return propre;
    }

    /** Vrai si l'adresse est sous le domaine de la messagerie. */
    public boolean professionnelle(String adresse) {
        return adresse != null && adresse.trim().toLowerCase(Locale.ROOT).endsWith("@" + domaine());
    }

    public boolean libre(String adresse) {
        return utilisateurs.findByEmail(adresse).isEmpty() && !boites.existsByAdresse(adresse);
    }

    /** {@code prenom.nom}, sans accents ni espaces ; une partie vide est omise. */
    static String partieLocale(String prenom, String nom) {
        String p = mot(prenom);
        String n = mot(nom);
        String locale = p.isEmpty() ? n : n.isEmpty() ? p : p + "." + n;
        if (locale.isEmpty()) {
            throw new ConflitMetierException("ADRESSE_IMPOSSIBLE",
                    "Impossible de proposer une adresse professionnelle sans prénom ni nom.");
        }
        return locale.length() > LONGUEUR_MAX ? locale.substring(0, LONGUEUR_MAX).replaceAll("[.-]+$", "") : locale;
    }

    private static String mot(String valeur) {
        if (valeur == null) {
            return "";
        }
        String sansAccents = ACCENTS.matcher(Normalizer.normalize(valeur.trim(), Normalizer.Form.NFD)).replaceAll("");
        String minuscules = sansAccents.toLowerCase(Locale.ROOT)
                .replace("æ", "ae").replace("œ", "oe").replace("ß", "ss")
                .replace("'", "").replace("’", "");
        String tirets = INTERDITS.matcher(minuscules.replaceAll("\\s+", "-")).replaceAll("");
        return TIRETS.matcher(tirets).replaceAll("-").replaceAll("^-+|-+$", "");
    }
}
