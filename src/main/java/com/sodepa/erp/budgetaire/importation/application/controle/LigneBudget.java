package com.sodepa.erp.budgetaire.importation.application.controle;

import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;

import java.util.UUID;

/** Ligne contrôlée : ses codes désignent des objets actifs, son crédit est un entier positif ou nul. */
public record LigneBudget(int ligne, UUID structureId, String structureCode, UUID elementId, String elementCode,
                          UUID natureId, String natureCode, UUID sourceId, String sourceCode,
                          SectionBudgetaire section, SensBudgetaire sens, long credit, String commentaire) {
}
