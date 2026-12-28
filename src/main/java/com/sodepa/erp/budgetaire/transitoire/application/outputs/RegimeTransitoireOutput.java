package com.sodepa.erp.budgetaire.transitoire.application.outputs;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Régime transitoire d'un exercice.
 *
 * @param enVigueur autorisé, non levé, et budget pas encore exécutoire
 * @param lignes    lignes ouvertes au régime transitoire, avec leur plafond du mois
 */
public record RegimeTransitoireOutput(int annee, boolean autorise, boolean enVigueur, String referenceActe,
                                      String motif, List<NatureAutorisee> natures, String autorisePar,
                                      Instant autoriseLe, String levePar, Instant leveLe,
                                      List<LigneTransitoire> lignes) {

    public record NatureAutorisee(UUID id, String code, String libelle) {
    }

    /**
     * @param creditPrecedent crédit de la même ligne l'exercice précédent, nul si elle n'existait pas
     * @param plafond         ce qui peut être engagé depuis le 1er janvier, à ce jour
     */
    public record LigneTransitoire(UUID ligneId, String libelle, long creditPrecedent, long plafond, long consomme) {
    }
}
