package com.sodepa.erp.budgetaire.paie.application.outputs;

import java.time.Instant;
import java.util.List;

/**
 * Paie d'un mois.
 *
 * @param aSigner  bons qui attendent la signature du DG
 * @param aDecider l'utilisateur connecté peut les signer
 */
public record PaieMoisOutput(String periode, int mois, String libelle, String reference, long total, int bons,
                             int aSigner, boolean aDecider, String engageeParNom, Instant engageeLe,
                             List<LignePaieOutput> lignes) {
}
