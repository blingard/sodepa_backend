package com.sodepa.erp.budgetaire.execution.application;

import com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeOperation;

import java.util.List;
import java.util.UUID;

/**
 * Une opération vient de s'enregistrer dans le journal (US-BUD-225).
 *
 * <p>
 * Publié dans la transaction de l'opération : un écouteur attend sa validation
 * pour prévenir qui que ce soit, sans quoi une alerte partirait pour une
 * dépense finalement annulée. Un rejeu ne publie rien.
 * </p>
 */
public record OperationEnregistree(UUID operationId, TypeOperation type, UUID exerciceId, List<Ligne> lignes) {

    /** Montants d'une ligne touchée, en FCFA. */
    public record Ligne(UUID ligneId, long creditOuvert, long engageAvant, long engageApres, long disponible) {
    }
}
