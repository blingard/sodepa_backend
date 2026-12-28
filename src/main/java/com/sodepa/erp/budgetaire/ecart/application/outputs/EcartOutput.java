package com.sodepa.erp.budgetaire.ecart.application.outputs;

import com.sodepa.erp.budgetaire.ecart.infrastructure.entities.NatureEcart;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Écart d'une ligne à la fin d'un mois.
 *
 * @param attendu  crédit de la ligne pour un dépassement ; pour une économie, sa part au prorata des mois écoulés
 * @param consomme liquidé pour un dépassement, engagé pour une économie
 * @param montant  différence entre les deux, positive
 * @param taux     consommé / attendu, en pourcentage ; nul sans crédit
 * @param cause    nulle tant que l'écart n'est pas expliqué
 */
public record EcartOutput(UUID ligneId, String reference, String libelle, UUID structureId, String structure,
                          NatureEcart nature, String natureLibelle, long credit, long attendu, long consomme, long montant,
                          BigDecimal taux, String cause, String expliqueParNom, Instant expliqueLe,
                          List<PieceEcartOutput> pieces) {

    public record PieceEcartOutput(UUID id, String nom) {
    }
}
