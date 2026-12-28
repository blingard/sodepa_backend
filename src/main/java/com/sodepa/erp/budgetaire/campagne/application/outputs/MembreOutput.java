package com.sodepa.erp.budgetaire.campagne.application.outputs;

import com.sodepa.erp.budgetaire.campagne.application.RoleMembre;

import java.util.UUID;

/** Membre du groupe de travail. */
public record MembreOutput(UUID utilisateurId, String nom, RoleMembre role, String roleLibelle) {
}
