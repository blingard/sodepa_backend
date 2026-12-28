package com.sodepa.erp.budgetaire.rapport.application.inputs;

import com.sodepa.erp.budgetaire.rapport.infrastructure.entities.TypeRapport;

/** @param periode mois ou trimestre, selon le type */
public record GenererRapportsInput(TypeRapport type, Integer annee, Integer periode) {
}
