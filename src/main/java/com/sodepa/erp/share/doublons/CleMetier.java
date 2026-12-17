package com.sodepa.erp.share.doublons;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Normalise les valeurs qui identifient une entité dans la vie réelle, pour
 * que « MBARGA  Jéan » et « Mbarga Jean » se reconnaissent : sans accents,
 * sans casse, sans espaces en trop.
 *
 * <p>La fonction SQL {@code sodepa_cle} (changelog 74.0) applique exactement la
 * même table : les deux doivent rester alignées, sinon une fiche en base
 * n'est plus reconnue.</p>
 */
public final class CleMetier {

    static final String AVEC = "ÀÁÂÃÄÅÇÈÉÊËÌÍÎÏÑÒÓÔÕÖÙÚÛÜÝŸŒÆàáâãäåçèéêëìíîïñòóôõöùúûüýÿœæ ’";
    static final String SANS = "aaaaaaceeeeiiiinooooouuuuyyoaaaaaaaceeeeiiiinooooouuuuyyoa '";

    /** Séparateur des parties d'une clé composée, à l'identique en SQL. */
    public static final String SEPARATEUR = "|";

    private CleMetier() {
    }

    /** Une valeur normalisée ; chaîne vide pour une valeur absente. */
    public static String normaliser(String texte) {
        if (texte == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(texte.length());
        for (char c : texte.toCharArray()) {
            int i = AVEC.indexOf(c);
            sb.append(i >= 0 ? SANS.charAt(i) : c);
        }
        return sb.toString().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").strip();
    }

    /**
     * Clé de plusieurs valeurs : textes normalisés, dates au format ISO,
     * séparés par {@link #SEPARATEUR}. En SQL :
     * {@code sodepa_cle(a) || '|' || coalesce(to_char(d, 'YYYY-MM-DD'), '')}.
     */
    public static String de(Object... parties) {
        return Arrays.stream(parties)
                .map(p -> p instanceof LocalDate d ? d.toString() : normaliser(Objects.toString(p, null)))
                .collect(Collectors.joining(SEPARATEUR));
    }

    /** Vrai si toutes les parties d'une clé sont vides : rien à comparer. */
    public static boolean estVide(String cle) {
        return cle == null || cle.replace(SEPARATEUR, "").isBlank();
    }
}
