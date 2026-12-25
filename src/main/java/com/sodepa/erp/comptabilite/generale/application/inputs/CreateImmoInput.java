package com.sodepa.erp.comptabilite.generale.application.inputs;

import com.sodepa.erp.utils.ModeAmortissement;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Création d'une immobilisation (couche applicative). Le code est attribué à
 * la création réelle.
 *
 * @param motifDoublon motif qui maintient la création malgré un bien ressemblant
 */
public record CreateImmoInput(
    @NotBlank String designation,
    @NotNull BigDecimal valeurOrigine,
    @NotNull LocalDate dateAcquisition,
    @NotNull LocalDate dateMiseEnService,
    @NotNull ModeAmortissement modeAmortissement,
    @NotNull Integer dureeUtile,
    BigDecimal valeurResiduelle,
    String motifDoublon
) {
}
