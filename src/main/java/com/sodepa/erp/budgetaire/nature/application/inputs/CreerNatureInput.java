package com.sodepa.erp.budgetaire.nature.application.inputs;

import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;

/**
 * Demande de création d'une nature. Le code ({@code NAT-AAAA-NNNN}) est
 * attribué à la création réelle, jamais saisi.
 *
 * @param libelle      libellé (« Ventes de bovins »)
 * @param section      fonctionnement, investissement ou produits
 * @param sens         dépense ou recette
 * @param compteCode   code du compte SYSCOHADA (« 701 »), qui doit exister au plan comptable
 * @param motifDoublon motif qui maintient la création malgré une nature de même libellé
 */
public record CreerNatureInput(String libelle, SectionBudgetaire section, SensBudgetaire sens, String compteCode,
                               String motifDoublon) {
}
