package com.sodepa.erp.budgetaire.reallocation.presentation.requests;

import com.sodepa.erp.budgetaire.reallocation.application.DegreUrgence;

import java.util.UUID;

/** Fiche de demande ; l'adaptateur signale d'un coup toutes les rubriques qui manquent, pièces comprises. */
public record DemanderReallocationRequest(UUID ligneSourceId, UUID ligneCibleId, Long montant, String objet,
                                          String justification, DegreUrgence urgence, String impact, String risques) {
}
