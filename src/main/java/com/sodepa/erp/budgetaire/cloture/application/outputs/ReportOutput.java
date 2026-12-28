package com.sodepa.erp.budgetaire.cloture.application.outputs;

import com.sodepa.erp.budgetaire.cloture.infrastructure.entities.EtatReport;
import com.sodepa.erp.budgetaire.cloture.infrastructure.entities.NatureReport;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Report d'un reste.
 *
 * @param ligneADesigner aucune ligne de l'exercice suivant ne correspond : la décision attend qu'on en désigne une
 */
public record ReportOutput(UUID id, NatureReport nature, EtatReport etat, UUID engagementId, String engagementNumero,
                           String objet, String structure, long montant, List<LigneReportOutput> lignes,
                           boolean ligneADesigner, UUID engagementReporteId, String engagementReporteNumero,
                           String motifRefus, String proposeParNom, Instant proposeLe, String decideParNom,
                           Instant decideLe) {

    /** @param structureId structure de la ligne d'origine, que celle qui la reprend doit garder */
    public record LigneReportOutput(UUID ligneSourceId, String source, UUID structureId, UUID ligneCibleId, String cible,
                                    long montant) {
    }
}
