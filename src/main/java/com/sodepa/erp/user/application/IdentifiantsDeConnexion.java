package com.sodepa.erp.user.application;

import java.text.Normalizer;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Identifiant de connexion d'un compte, attribué à sa création réelle et
 * jamais saisi : {@code prénom.nom} en minuscules, sans accents ni espaces
 * ({@code jean-paul.ella}), suivi d'un numéro quand il est déjà pris
 * ({@code jean-paul.ella2}, {@code jean-paul.ella3}…).
 */
public final class IdentifiantsDeConnexion {

    private static final Pattern ACCENTS = Pattern.compile("\\p{M}+");
    private static final Pattern INTERDITS = Pattern.compile("[^a-z0-9-]");
    private static final Pattern TIRETS = Pattern.compile("-{2,}");
    private static final int LONGUEUR_MAX = 64;

    private IdentifiantsDeConnexion() {
    }

    /**
     * @param pris vrai si l'identifiant est déjà porté par un compte, quelle que soit sa casse
     * @return le premier identifiant libre pour ce prénom et ce nom
     */
    public static String attribuer(String prenom, String nom, Predicate<String> pris) {
        String base = base(prenom, nom);
        for (int rang = 1; ; rang++) {
            String suffixe = rang == 1 ? "" : String.valueOf(rang);
            String candidat = base.length() + suffixe.length() > LONGUEUR_MAX
                    ? base.substring(0, LONGUEUR_MAX - suffixe.length()) + suffixe
                    : base + suffixe;
            if (!pris.test(candidat)) {
                return candidat;
            }
        }
    }

    /** {@code prénom.nom}, l'un ou l'autre seul s'il manque, {@code compte} si les deux manquent. */
    static String base(String prenom, String nom) {
        String p = mot(prenom);
        String n = mot(nom);
        String base = p.isEmpty() ? n : n.isEmpty() ? p : p + "." + n;
        if (base.isEmpty()) {
            return "compte";
        }
        return base.length() > LONGUEUR_MAX ? base.substring(0, LONGUEUR_MAX).replaceAll("[.-]+$", "") : base;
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
