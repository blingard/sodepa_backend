package com.sodepa.erp.budgetaire.reallocation.application.outputs;

import com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation;

import java.util.List;
import java.util.UUID;

/**
 * État consolidé des réallocations d'un exercice (US-BUD-308).
 *
 * @param seuilRepetition nombre de réallocations au-delà duquel une ligne est signalée
 */
public record EtatReallocationsOutput(int annee, long nombre, long montant, List<Synthese> parNiveauEtEtat,
                                      int seuilRepetition, List<LigneModifiee> lignesModifiees) {

    public record Synthese(int niveau, String niveauLibelle, EtatReallocation etat, String etatLibelle, long nombre,
                           long montant) {
    }

    /** Ligne qui a reçu ou cédé des crédits trop souvent dans l'exercice. */
    public record LigneModifiee(UUID ligneId, String reference, String libelle, String structure, long nombre,
                                long cede, long recu) {
    }
}
