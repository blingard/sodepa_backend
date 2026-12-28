package com.sodepa.erp.budgetaire.recette.application.inputs;

import com.sodepa.erp.budgetaire.recette.infrastructure.entities.EtatEncaissement;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

/** @param annee année d'encaissement ; nulle, toutes */
public record ListerEncaissementsInput(Integer annee, Integer mois, UUID structureId, EtatEncaissement etat, String texte,
                                       Pageable pageable) {
}
