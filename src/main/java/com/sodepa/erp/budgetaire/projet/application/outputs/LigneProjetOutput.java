package com.sodepa.erp.budgetaire.projet.application.outputs;

import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;

import java.time.Instant;
import java.util.UUID;

/** @param aArbitrer l'utilisateur peut arbitrer cette ligne */
public record LigneProjetOutput(UUID id, String reference, String libelle, String structure, String programme,
                                SectionBudgetaire section, SensBudgetaire sens, String source, long propose,
                                Long arbitre, Long retenu, String commentaire, String arbitrePar, Instant arbitreLe,
                                boolean aArbitrer) {
}
