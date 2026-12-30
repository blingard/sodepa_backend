package com.sodepa.erp.budgetaire.projet.application.outputs;

import com.sodepa.erp.budgetaire.programmation.application.EtatDossier;
import com.sodepa.erp.budgetaire.projet.application.TypeProposition;

import java.time.Instant;
import java.util.UUID;

/**
 * Proposition attendue d'un programme ou d'une unité.
 *
 * @param etat nul tant que rien n'est saisi
 * @param mien l'utilisateur la prépare
 * @param sansObjetMotif pourquoi le programme n'a rien à budgétiser ; nul si la proposition est chiffrée
 */
public record PropositionResumeOutput(TypeProposition type, UUID objetId, String libelle, EtatDossier etat,
                                      String motifRenvoi, Instant soumisLe, long depenses, long recettes,
                                      boolean mien, String sansObjetMotif) {
}
