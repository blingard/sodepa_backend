package com.sodepa.erp.budgetaire.projet.application.outputs;

import com.sodepa.erp.budgetaire.projet.application.TypeProposition;

import java.time.Instant;
import java.util.List;

/** Ligne, propositions qu'elle additionne et arbitrages successifs. */
public record LigneProjetDetailOutput(LigneProjetOutput ligne, List<Origine> origines, List<Arbitrage> arbitrages) {

    public record Origine(TypeProposition type, String libelle, long montant, String justification) {
    }

    public record Arbitrage(long avant, long apres, String commentaire, String par, Instant le) {
    }
}
