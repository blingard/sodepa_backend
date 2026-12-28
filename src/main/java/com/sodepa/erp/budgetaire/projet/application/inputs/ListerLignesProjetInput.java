package com.sodepa.erp.budgetaire.projet.application.inputs;

import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

/** Un filtre nul ne restreint rien. */
public record ListerLignesProjetInput(Integer annee, int numero, UUID structureId, UUID programmeId, SectionBudgetaire section, boolean arbitrees, String recherche, Pageable pageable) {
}
