package com.sodepa.erp.budgetaire.projet.application.outputs;

import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;
import com.sodepa.erp.budgetaire.projet.application.VoletBudget;

import java.util.UUID;

/**
 * Ligne proposée.
 *
 * @param creditPrecedent  crédit ouvert de l'exercice en cours, relevé à la reprise
 * @param realisePrecedent liquidé, ou recettes des douze derniers mois
 */
public record LigneProposeeOutput(UUID id, VoletBudget volet, String voletLibelle, UUID structureId, String structure,
                                  UUID elementId, String elementCode, String elementLibelle, UUID natureId,
                                  String natureCode, String natureLibelle, SensBudgetaire sens, UUID sourceId,
                                  String source, long montant, String justification, Long creditPrecedent,
                                  Long engagePrecedent, Long realisePrecedent) {
}
