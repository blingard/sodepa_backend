package com.sodepa.erp.budgetaire.projet.application.outputs;

import com.sodepa.erp.budgetaire.projet.application.EtatProjet;

import java.time.Instant;

/** Projet de budget dans la liste de ses versions. */
public record ProjetResumeOutput(int numero, EtatProjet etat, String etatLibelle, String consolidePar,
                                 Instant consolideLe) {
}
