package com.sodepa.erp.budgetaire.reallocation.application;

import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;
import com.sodepa.erp.budgetaire.source.infrastructure.entities.TypeSourceFinancement;

import java.util.UUID;

/**
 * Ligne que touche une réallocation : ce qui la classe et ce qu'il en reste.
 *
 * @param compte compte SYSCOHADA de sa nature
 * @param source origine de ses fonds ; nulle si elle n'en a pas
 */
public record LigneReallocation(UUID id, UUID exerciceId, UUID structureId, String codeElement, String libelleElement,
                                String codeNature, String libelleNature, SensBudgetaire sens, SectionBudgetaire section,
                                String compte, TypeSourceFinancement source, Long creditInitial, Long creditOuvert,
                                Long misDeCote, Long engage) {

    /** « P01-A01-01-T01 × 6043 ». */
    public String reference() {
        return codeElement + " × " + codeNature;
    }

    public String libelle() {
        return libelleElement + " / " + libelleNature;
    }

    /** Ce qui ne peut plus être cédé : réservé par un visa, ou engagé (H-25). */
    public long consomme() {
        return misDeCote + engage;
    }

    public long disponible() {
        return creditOuvert - consomme();
    }
}
