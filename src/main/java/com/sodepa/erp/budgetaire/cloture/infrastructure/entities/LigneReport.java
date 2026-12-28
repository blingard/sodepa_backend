package com.sodepa.erp.budgetaire.cloture.infrastructure.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.util.UUID;

/**
 * Part d'un report portée par une ligne.
 *
 * @param ligneCibleId ligne de l'exercice suivant ; nulle tant qu'aucune ne correspond (US-BUD-408)
 */
@Embeddable
public record LigneReport(@Column(name = "ligne_source_id", nullable = false) UUID ligneSourceId,
                          @Column(name = "ligne_cible_id") UUID ligneCibleId,
                          @Column(nullable = false) long montant) {
}
