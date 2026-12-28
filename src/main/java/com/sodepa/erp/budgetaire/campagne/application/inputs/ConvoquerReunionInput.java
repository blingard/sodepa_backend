package com.sodepa.erp.budgetaire.campagne.application.inputs;

import com.sodepa.erp.budgetaire.campagne.application.TypeReunion;

import java.time.Instant;

/** Convocation d'une réunion. */
public record ConvoquerReunionInput(Integer annee, TypeReunion type, String objet, Instant prevueLe, String lieu, String ordreDuJour) {
}
