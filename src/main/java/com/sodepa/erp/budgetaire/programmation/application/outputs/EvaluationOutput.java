package com.sodepa.erp.budgetaire.programmation.application.outputs;

import com.sodepa.erp.budgetaire.programmation.application.ContenuEvaluation;
import com.sodepa.erp.budgetaire.programmation.application.EtatDossier;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Rapport d'évaluation ; sans état ni contenu tant que personne ne l'a généré.
 *
 * @param aRediger l'utilisateur peut encore l'analyser et le déposer
 */
public record EvaluationOutput(int annee, EtatDossier etat, ContenuEvaluation contenu, String synthese,
                               List<AnalyseOutput> analyses, String genereePar, Instant genereeLe, String deposeePar,
                               Instant deposeeLe, boolean aGenerer, boolean aRediger) {

    public record AnalyseOutput(UUID programmeId, String analyse, String redigeePar, Instant redigeeLe) {
    }
}
