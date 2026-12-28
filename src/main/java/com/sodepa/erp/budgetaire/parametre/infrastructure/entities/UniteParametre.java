package com.sodepa.erp.budgetaire.parametre.infrastructure.entities;

import com.sodepa.erp.share.erreurs.RequeteInvalideException;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Unité d'un paramètre, et ce qu'elle admet comme valeur.
 *
 * <p>
 * Le contrôle vit ici plutôt que dans l'adaptateur : il dépend de l'unité, pas
 * du paramètre. Un montant en FCFA n'a pas de décimale (CT-BUD-08) ; un taux
 * en a au plus deux et ne dépasse pas 100 % ; un jour du mois s'arrête au 28
 * pour exister tous les mois, février compris.
 * </p>
 */
public enum UniteParametre {

    FCFA(1, null, 0, "un montant en FCFA entier, d'au moins 1"),
    POURCENT(null, new BigDecimal("100"), 2, "un taux supérieur à 0 et d'au plus 100 %, avec deux décimales au plus"),
    JOURS(1, null, 0, "un nombre entier de jours, d'au moins 1"),
    MOIS(1, null, 0, "un nombre entier de mois, d'au moins 1"),
    ANNEES(1, null, 0, "un nombre entier d'années, d'au moins 1"),
    JOUR_DU_MOIS(1, new BigDecimal("28"), 0, "un jour du mois entre 1 et 28"),
    /** Du lundi au vendredi ; l'ERP ne tient pas de calendrier des jours fériés. */
    JOURS_OUVRES(1, null, 0, "un nombre entier de jours ouvrés, d'au moins 1"),
    NOMBRE(1, null, 0, "un nombre entier, d'au moins 1"),
    /** Niveau de décision d'une réallocation : 1 (DG), 2 (comité puis DG) ou 3 (Conseil d'Administration). */
    NIVEAU(1, new BigDecimal("3"), 0, "un niveau de décision : 1, 2 ou 3");

    /** Plus petite valeur admise ; {@code null} : strictement positive. */
    private final Integer minimum;
    private final BigDecimal maximum;
    private final int decimales;
    private final String attendu;

    UniteParametre(Integer minimum, BigDecimal maximum, int decimales, String attendu) {
        this.minimum = minimum;
        this.maximum = maximum;
        this.decimales = decimales;
        this.attendu = attendu;
    }

    /**
     * @return la valeur sans zéros superflus
     * @throws RequeteInvalideException {@code VALEUR_INVALIDE} si l'unité ne l'admet pas
     */
    public BigDecimal valide(BigDecimal valeur) {
        if (valeur == null) {
            throw new RequeteInvalideException("VALEUR_OBLIGATOIRE", "Indiquez la nouvelle valeur.");
        }
        BigDecimal normalisee = affichable(valeur);
        boolean tropBas = minimum == null
                ? normalisee.signum() <= 0
                : normalisee.compareTo(BigDecimal.valueOf(minimum)) < 0;
        boolean tropHaut = maximum != null && normalisee.compareTo(maximum) > 0;
        if (tropBas || tropHaut || Math.max(normalisee.scale(), 0) > decimales) {
            throw new RequeteInvalideException("VALEUR_INVALIDE", "La valeur attendue est " + attendu + ".");
        }
        return normalisee;
    }

    /** La valeur telle qu'un message la cite : « 750 000 FCFA », « 5 % », « 15 jours », « le 5 du mois ». */
    public String formater(BigDecimal valeur) {
        DecimalFormatSymbols symboles = DecimalFormatSymbols.getInstance(Locale.FRANCE);
        symboles.setGroupingSeparator(' ');
        String nombre = new DecimalFormat("#,##0.##", symboles).format(affichable(valeur));
        return switch (this) {
            case FCFA -> nombre + " FCFA";
            case POURCENT -> nombre + " %";
            case JOURS -> nombre + " jours";
            case MOIS -> nombre + " mois";
            case ANNEES -> nombre + " ans";
            case JOUR_DU_MOIS -> "le " + nombre + " du mois";
            case JOURS_OUVRES -> nombre + " jours ouvrés";
            case NOMBRE -> nombre;
            case NIVEAU -> "niveau " + nombre;
        };
    }

    /**
     * La valeur sans zéros de fin, et sans notation scientifique : stockée en
     * {@code numeric(18,4)}, 500 000 se relit {@code 500000.0000}, et
     * {@code stripTrailingZeros} seul en ferait {@code 5E+5}.
     */
    public static BigDecimal affichable(BigDecimal valeur) {
        if (valeur == null) {
            return null;
        }
        BigDecimal sansZeros = valeur.stripTrailingZeros();
        return sansZeros.scale() < 0 ? sansZeros.setScale(0) : sansZeros;
    }
}
