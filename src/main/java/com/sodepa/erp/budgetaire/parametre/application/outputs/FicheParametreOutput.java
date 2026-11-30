package com.sodepa.erp.budgetaire.parametre.application.outputs;

import java.util.List;

/**
 * Un paramètre avec tout son historique, valeurs annulées comprises.
 *
 * @param parametre le paramètre et sa valeur du jour
 * @param valeurs   ses valeurs, la plus récente date d'effet d'abord
 */
public record FicheParametreOutput(ParametreOutput parametre, List<ValeurParametreOutput> valeurs) {
}
