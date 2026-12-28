package com.sodepa.erp.budgetaire.ecart.application.outputs;

import java.math.BigDecimal;
import java.util.List;

/**
 * Écarts d'un mois (US-BUD-403).
 *
 * @param seuilEconomie part du crédit attendu sous laquelle une ligne est à expliquer, en pourcentage
 */
public record EcartsDuMoisOutput(int annee, int mois, String periode, BigDecimal seuilEconomie, int sansExplication,
                                 List<EcartOutput> ecarts) {
}
