package com.sodepa.erp.budgetaire.engagement.application.inputs;

import com.sodepa.erp.budgetaire.depense.application.TypeDepense;

/** Point à ajouter à la liste de contrôle d'un type de dépense. */
public record AjouterPointControleInput(TypeDepense typeDepense, String libelle) {
}
