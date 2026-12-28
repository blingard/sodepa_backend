package com.sodepa.erp.budgetaire.reallocation.application.outputs;

import com.sodepa.erp.budgetaire.reallocation.application.SensAvis;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Avis motivé du comité de réallocation. */
public record AvisComiteOutput(LocalDate seanceLe, List<String> membres, SensAvis sens, String sensLibelle,
                               String opportunite, String regularite, String soutenabilite, String priorite,
                               String financement, String enregistreParNom, Instant enregistreLe) {
}
