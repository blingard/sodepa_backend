package com.sodepa.erp.budgetaire.reallocation.application.outputs;

import com.sodepa.erp.budgetaire.reallocation.application.PointAnalyse;

import java.time.Instant;
import java.util.List;

/** Note technique et financière de l'analyse ; le document signé est dans les pièces. */
public record NoteTechniqueOutput(String synthese, List<PointAnalyseOutput> points, String analyseeParNom,
                                  Instant analyseeLe) {

    public record PointAnalyseOutput(PointAnalyse point, String libelle, boolean satisfait, String observation) {
    }
}
