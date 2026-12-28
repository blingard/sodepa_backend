package com.sodepa.erp.budgetaire.projet.application.inputs;

import com.sodepa.erp.budgetaire.projet.application.TypeProposition;

import java.util.UUID;

/** @param objetId programme pour un PPA, structure pour un avant-projet */
public record PropositionInput(Integer annee, TypeProposition type, UUID objetId) {
}
