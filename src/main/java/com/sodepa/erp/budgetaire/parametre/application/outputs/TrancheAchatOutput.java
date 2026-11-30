package com.sodepa.erp.budgetaire.parametre.application.outputs;

import com.sodepa.erp.budgetaire.parametre.application.TrancheAchat;
import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.CodeParametre;

import java.math.BigDecimal;

/**
 * Une tranche d'achat, bornée par les seuils en vigueur à une date.
 *
 * @param tranche    tranche
 * @param libelle    procédure qu'elle impose
 * @param seuil      paramètre qui fixe son début ; absent pour la première
 * @param montantMin premier montant de la tranche, en FCFA
 * @param montantMax dernier montant de la tranche ; absent pour la dernière, sans plafond
 */
public record TrancheAchatOutput(
        TrancheAchat tranche,
        String libelle,
        CodeParametre seuil,
        BigDecimal montantMin,
        BigDecimal montantMax
) {
}
