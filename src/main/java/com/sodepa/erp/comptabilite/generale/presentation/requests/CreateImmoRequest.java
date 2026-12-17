package com.sodepa.erp.comptabilite.generale.presentation.requests;

import com.sodepa.erp.utils.ModeAmortissement;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Création d'une immobilisation : c'est aussi le formulaire d'une étape de
 * circuit. Le code est attribué par le système à la création réelle.
 *
 * @param motifDoublon pourquoi maintenir la création quand un bien de même désignation, acquis le même jour, existe ou attend
 */
public record CreateImmoRequest(
    @NotBlank @Size(max = 255) String designation,
    @NotNull @Positive BigDecimal valeurOrigine,
    @NotNull LocalDate dateAcquisition,
    @NotNull LocalDate dateMiseEnService,
    @NotNull ModeAmortissement modeAmortissement,
    @NotNull @Positive Integer dureeUtile,
    BigDecimal valeurResiduelle,
    @Size(max = 1000) String motifDoublon
) {
}
