package com.sodepa.erp.budgetaire.commun.export;

/**
 * Colonne d'un tableau exporté.
 *
 * @param libelle  en-tête
 * @param nature   comment écrire et aligner ses valeurs
 * @param largeur  largeur relative (PDF) et en caractères (Excel)
 */
public record ColonneExport(String libelle, NatureColonne nature, int largeur) {

    public enum NatureColonne {
        /** Texte libre, aligné à gauche. */
        TEXTE,
        /** Montant en FCFA ({@code Long}), aligné à droite, séparateur de milliers. */
        MONTANT,
        /** Taux en pourcentage ({@code BigDecimal}, 81.0 pour 81 %), aligné à droite. */
        TAUX,
        /** {@code LocalDate}, jj/mm/aaaa. */
        DATE,
        /** {@code Instant}, jj/mm/aaaa hh:mm, heure de Douala. */
        DATE_HEURE
    }
}
