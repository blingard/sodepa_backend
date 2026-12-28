package com.sodepa.erp.budgetaire.campagne.application.inputs;

import com.sodepa.erp.budgetaire.campagne.application.RoleMembre;

import java.util.List;
import java.util.UUID;

/** Membres que la décision désignera. */
public record PreparerGroupeInput(Integer annee, List<Membre> membres) {

    public record Membre(UUID utilisateurId, RoleMembre role) {
    }
}
