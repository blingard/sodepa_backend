package com.sodepa.erp.user.application.inputs;

import org.springframework.data.domain.Pageable;

/**
 * Recherche dans l'annuaire : une saisie libre et une page.
 *
 * @param q        texte saisi, cherché dans « prénom nom », « nom prénom » et
 *                 l'identifiant de connexion ; vide, toute la liste
 * @param pageable page demandée ; le tri est imposé (nom, puis prénom)
 */
public record RechercheAnnuaireInput(String q, Pageable pageable) {
}
