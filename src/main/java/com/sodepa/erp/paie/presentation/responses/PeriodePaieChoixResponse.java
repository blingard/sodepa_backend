package com.sodepa.erp.paie.presentation.responses;

import com.sodepa.erp.paie.infrastructure.entities.StatutPeriodePaie;

import java.time.LocalDate;
import java.util.UUID;

/** Une période de paie à reconnaître ou à choisir, sans la masse salariale. */
public record PeriodePaieChoixResponse(
        UUID id,
        String code,
        Integer mois,
        Integer annee,
        LocalDate dateDebut,
        LocalDate dateFin,
        StatutPeriodePaie statut) {
}
