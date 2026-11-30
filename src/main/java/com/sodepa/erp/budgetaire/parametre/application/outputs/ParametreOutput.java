package com.sodepa.erp.budgetaire.parametre.application.outputs;

import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.CodeParametre;
import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.DomaineParametre;
import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.UniteParametre;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Un paramètre et sa valeur à une date donnée.
 *
 * @param code               code, stable : les modules le citent
 * @param libelle            libellé
 * @param unite              unité de la valeur
 * @param domaine            module qui la lit
 * @param source             texte d'où vient la valeur initiale
 * @param date               date de lecture
 * @param valeur             valeur en vigueur à cette date ; absente si aucune ne l'est encore
 * @param dateEffet          date d'effet de cette valeur
 * @param acteReference      acte qui la fonde
 * @param prochaineValeur    prochaine valeur programmée après la date de lecture
 * @param prochaineDateEffet sa date d'effet
 */
public record ParametreOutput(
        CodeParametre code,
        String libelle,
        UniteParametre unite,
        DomaineParametre domaine,
        String source,
        LocalDate date,
        BigDecimal valeur,
        LocalDate dateEffet,
        String acteReference,
        BigDecimal prochaineValeur,
        LocalDate prochaineDateEffet
) {
}
