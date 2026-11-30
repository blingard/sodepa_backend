package com.sodepa.erp.budgetaire.parametre.application.outputs;

import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.CodeParametre;
import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.UniteParametre;
import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.ValeurParametreEntity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Une valeur datée d'un paramètre, telle que la lit le client.
 *
 * @param id              identifiant, à passer à {@code init_annuler}
 * @param code            paramètre
 * @param valeur          valeur, sans zéros superflus
 * @param dateEffet       date à partir de laquelle elle s'applique
 * @param acteReference   note de service ou texte qui la fonde
 * @param etat            en vigueur, programmée, remplacée ou annulée, à la date de lecture
 * @param motifAnnulation motif, si la valeur a été annulée
 * @param creePar         auteur de la demande ({@code SYSTEME} pour une valeur initiale)
 * @param creeLe          date de la demande
 * @param validePar       validateur
 * @param valideLe        date de validation
 * @param annuleePar      auteur de la demande d'annulation
 * @param annuleeLe       date de l'annulation
 */
public record ValeurParametreOutput(
        UUID id,
        CodeParametre code,
        BigDecimal valeur,
        LocalDate dateEffet,
        String acteReference,
        EtatValeurParametre etat,
        String motifAnnulation,
        String creePar,
        Instant creeLe,
        String validePar,
        Instant valideLe,
        String annuleePar,
        Instant annuleeLe
) {

    public static ValeurParametreOutput depuis(ValeurParametreEntity v, EtatValeurParametre etat) {
        return new ValeurParametreOutput(v.getId(), v.getCode(), UniteParametre.affichable(v.getValeur()),
                v.getDateEffet(), v.getActeReference(), etat, v.getMotifAnnulation(), v.getCreePar(), v.getCreeLe(),
                v.getValidePar(), v.getValideLe(), v.getAnnuleePar(), v.getAnnuleeLe());
    }
}
