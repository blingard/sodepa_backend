package com.sodepa.erp.budgetaire.campagne.application.inputs;

import java.time.LocalDate;

/** @param annee exercice à préparer */
public record OuvrirCampagneInput(Integer annee, String circulaireReference, LocalDate circulaireRecueLe, String orientations) {
}
