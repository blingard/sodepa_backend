package com.sodepa.erp.user.application.outputs;

import java.util.UUID;

/**
 * Entrée de l'annuaire : de quoi désigner une personne, et rien de plus.
 *
 * <p>
 * Ni e-mail, ni téléphone, ni habilitation : l'annuaire est ouvert à tout
 * compte connecté, puisque tout écran qui désigne un responsable en a besoin.
 * La fiche complète ({@link UserOutput}) reste réservée à la gestion des
 * comptes.
 * </p>
 *
 * @param id        identifiant du compte, celui que les référentiels enregistrent
 * @param nomComplet « Prénom NOM », tel que les écrans l'affichent ailleurs
 * @param actif     toujours vrai aujourd'hui : l'annuaire ne rend que les comptes actifs
 */
public record AnnuaireUtilisateurOutput(UUID id, String nomComplet, boolean actif) {
}
