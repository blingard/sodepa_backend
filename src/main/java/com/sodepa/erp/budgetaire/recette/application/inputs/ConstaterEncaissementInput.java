package com.sodepa.erp.budgetaire.recette.application.inputs;

import com.sodepa.erp.budgetaire.recette.infrastructure.entities.LieuEncaissement;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Encaissement à imputer.
 *
 * @param cle         identifie l'encaissement ; la même clé renvoyée est sans effet
 * @param structureId structure choisie à l'écran ; sinon {@code unite} la désigne
 * @param unite       code ou intitulé de l'unité qui a encaissé
 * @param natureId    nature choisie à l'écran ; sinon {@code nature} la désigne
 * @param nature      code ou libellé de la nature : « ventes de bovins »
 * @param reference   quittance ou bordereau
 */
public record ConstaterEncaissementInput(String cle, UUID structureId, String unite, UUID natureId, String nature,
                                         Long montant, LocalDate dateEncaissement, LieuEncaissement lieu,
                                         String reference, String payeur) {
}
