package com.sodepa.erp.budgetaire.commun;

import com.sodepa.erp.share.erreurs.RequeteInvalideException;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Mois et trimestres des états du budget, nommés comme la SODEPA les écrit. */
public final class Periodes {

    private static final DateTimeFormatter MOIS = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH);

    private Periodes() {
    }

    /** @throws RequeteInvalideException si le mois n'est pas entre 1 et 12 */
    public static YearMonth mois(Integer annee, Integer mois) {
        if (annee == null || mois == null || mois < 1 || mois > 12) {
            throw new RequeteInvalideException("MOIS_OBLIGATOIRE", "Indiquez l'année et le mois, de 1 à 12.");
        }
        return YearMonth.of(annee, mois);
    }

    /** « mars 2027 ». */
    public static String libelle(YearMonth mois) {
        return MOIS.format(mois);
    }

    /** « 1er trimestre 2027 ». */
    public static String trimestre(int annee, int trimestre) {
        return trimestre + (trimestre == 1 ? "er" : "e") + " trimestre " + annee;
    }
}
