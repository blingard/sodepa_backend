package com.sodepa.erp.budgetaire.commun.export;

import com.sodepa.erp.budgetaire.commun.export.ColonneExport.NatureColonne;

import java.util.function.Function;

/** Colonne d'une liste exportée : son en-tête, et ce qu'elle lit dans chaque élément. */
public record Colonne<T>(ColonneExport entete, Function<T, Object> valeur) {

    public static <T> Colonne<T> texte(String libelle, int largeur, Function<T, Object> valeur) {
        return new Colonne<>(new ColonneExport(libelle, NatureColonne.TEXTE, largeur), valeur);
    }

    public static <T> Colonne<T> montant(String libelle, Function<T, Object> valeur) {
        return new Colonne<>(new ColonneExport(libelle, NatureColonne.MONTANT, 14), valeur);
    }

    public static <T> Colonne<T> jour(String libelle, Function<T, Object> valeur) {
        return new Colonne<>(new ColonneExport(libelle, NatureColonne.DATE, 12), valeur);
    }

    public static <T> Colonne<T> instant(String libelle, Function<T, Object> valeur) {
        return new Colonne<>(new ColonneExport(libelle, NatureColonne.DATE_HEURE, 16), valeur);
    }
}
