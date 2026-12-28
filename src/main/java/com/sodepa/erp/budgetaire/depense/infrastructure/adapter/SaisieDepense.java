package com.sodepa.erp.budgetaire.depense.infrastructure.adapter;

import com.sodepa.erp.share.erreurs.RequeteInvalideException;

import java.util.Locale;

/** Contrôles de saisie et mises en forme communs aux pièces de dépense. */
public final class SaisieDepense {

    private SaisieDepense() {
    }

    /** Texte obligatoire, sans espaces autour. */
    public static String texte(String valeur, int longueurMax, String code, String message) {
        if (valeur == null || valeur.isBlank()) {
            throw new RequeteInvalideException(code, message);
        }
        String propre = valeur.strip();
        if (propre.length() > longueurMax) {
            throw new RequeteInvalideException(code, message + " (" + longueurMax + " caractères au plus)");
        }
        return propre;
    }

    /** « 1 000 000 FCFA ». */
    public static String fcfa(long montant) {
        return String.format(Locale.FRANCE, "%,d FCFA", montant);
    }

    /** Motif {@code like} d'une recherche ; « % », qui accepte tout, si elle est vide. */
    public static String motifRecherche(String texte) {
        return texte == null || texte.isBlank() ? "%" : "%" + texte.strip().toLowerCase(Locale.ROOT) + "%";
    }
}
