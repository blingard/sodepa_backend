package com.sodepa.erp.budgetaire.reallocation.application.outputs;

import com.sodepa.erp.budgetaire.reallocation.application.ActionReallocation;

import java.time.Instant;

/** Une étape du dossier ; sans auteur, c'est une relance de l'ERP. */
public record EtapeReallocationOutput(ActionReallocation action, String libelle, String acteurNom, Instant le,
                                      String commentaire) {
}
