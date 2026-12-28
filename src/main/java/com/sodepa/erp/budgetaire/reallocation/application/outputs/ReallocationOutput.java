package com.sodepa.erp.budgetaire.reallocation.application.outputs;

import com.sodepa.erp.budgetaire.reallocation.application.DegreUrgence;
import com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Demande de réallocation, telle que les listes la montrent.
 *
 * @param niveau              1, 2 ou 3 (RG-BUD-018)
 * @param exceptionnelle      urgence qui ouvre la mesure conservatoire du DG (RG-BUD-017)
 * @param echeanceAvis        dernier jour laissé au comité ; nulle hors du comité
 * @param mesureConservatoire exécutée sur ordre du DG, avant tout avis
 */
public record ReallocationOutput(UUID id, String numero, UUID exerciceId, int annee, LigneReallocationOutput source,
                                 LigneReallocationOutput cible, long montant, String objet, DegreUrgence urgence,
                                 String urgenceLibelle, boolean exceptionnelle, int niveau, String niveauLibelle,
                                 EtatReallocation etat, String etatLibelle, String demandeur, String demandeurNom,
                                 Instant demandeLe, LocalDate echeanceAvis, String decisionNumero, Instant decideeLe,
                                 boolean mesureConservatoire, String resolutionReference, Instant executeeLe) {
}
