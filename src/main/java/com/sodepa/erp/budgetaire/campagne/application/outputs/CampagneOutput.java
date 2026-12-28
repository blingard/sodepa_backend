package com.sodepa.erp.budgetaire.campagne.application.outputs;

import com.sodepa.erp.budgetaire.campagne.application.EtatActe;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Campagne vue par l'utilisateur.
 *
 * @param faites    étapes faites
 * @param enRetard  étapes en retard
 * @param aRediger  l'utilisateur peut encore changer la lettre
 * @param aSigner   l'utilisateur peut signer ou rendre la lettre
 * @param aPiloter  l'utilisateur peut déposer un livrable et déplacer une échéance
 * @param projetVisible l'utilisateur peut lire le projet de budget de toutes les structures
 */
public record CampagneOutput(UUID id, int annee, EtatActe etat, EtatExercice etatExercice, String circulaireReference,
                             LocalDate circulaireRecueLe, String orientations, String lettre, String motifRefus,
                             String ouvertePar, Instant ouverteLe, String soumisePar, Instant soumiseLe,
                             String signeePar, Instant signeeLe, int faites, int enRetard,
                             List<EtapeCampagneOutput> etapes, boolean aRediger, boolean aSigner, boolean aPiloter,
                             boolean projetVisible) {
}
