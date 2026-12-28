package com.sodepa.erp.budgetaire.visa.application.inputs;

import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.visa.infrastructure.entities.EtatVisa;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

/**
 * Filtres de la liste des visas ; un filtre nul ne restreint rien.
 *
 * @param plusDeJours visas accordés depuis plus de ce nombre de jours et toujours sans bon d'engagement
 */
public record ListerVisasInput(UUID exerciceId, UUID structureId, TypeDepense typeDepense, EtatVisa etat,
                               Integer plusDeJours, String texte, Pageable pageable) {
}
