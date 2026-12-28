package com.sodepa.erp.budgetaire.engagement.application.outputs;

import com.sodepa.erp.budgetaire.depense.application.TypeDepense;

import java.util.UUID;

/** Point de la liste de contrôle a priori. */
public record PointControleOutput(UUID id, TypeDepense typeDepense, String typeDepenseLibelle, String libelle, Integer ordre,
                                  boolean actif, String motifDesactivation) {
}
