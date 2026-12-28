package com.sodepa.erp.budgetaire.reallocation.application.outputs;

/**
 * Tableau type de la procédure ([PB] III 3 e), figé à l'exécution.
 *
 * @param creditOuvertSource crédit de la ligne source avant ce transfert ; il diffère du montant initial si une
 *                           réallocation l'avait déjà modifié
 * @param consomme           mis de côté et engagé
 * @param nouveauCredit      crédit de la ligne bénéficiaire après ce transfert
 */
public record TableauRectifieOutput(String ligneSource, String libelleSource, long montantInitial,
                                    long creditOuvertSource, long consomme, long disponible, long montantTransfere,
                                    String ligneBeneficiaire, String libelleBeneficiaire, long creditInitial,
                                    long nouveauCredit) {
}
