package com.sodepa.erp.budgetaire.cloture.application.outputs;

import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * État de clôture d'un exercice (US-BUD-407).
 *
 * @param cloturableLe            premier jour où la clôture peut être demandée
 * @param restes                  nombre de restes, traités ou non ; ils se lisent page par page
 * @param nonTraites              restes qui empêchent la clôture
 * @param creditsNonConsommes     crédits de dépense disponibles, ou annulés si l'exercice est clos
 * @param suivantExecutoire       l'exercice suivant accepte des reports
 * @param aValider                la clôture est demandée par quelqu'un d'autre que l'utilisateur
 */
public record ClotureOutput(int annee, EtatExercice etat, LocalDate cloturableLe, int restes,
                            int nonTraites, long montantNonTraite, List<ReportOutput> reports,
                            long creditsNonConsommes, boolean suivantExecutoire, String demandeeParNom,
                            Instant demandeeLe, String motifRefus, String closParNom, Instant closLe,
                            boolean aValider) {
}
