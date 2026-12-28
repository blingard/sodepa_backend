package com.sodepa.erp.budgetaire.rapport.application.outputs;

import com.sodepa.erp.budgetaire.rapport.infrastructure.entities.EtatRapport;
import com.sodepa.erp.budgetaire.rapport.infrastructure.entities.TypeRapport;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Rapport tel qu'une liste l'affiche.
 *
 * @param structure  nulle pour toute la SODEPA
 * @param enRetard   échéance dépassée sans remise
 * @param remettable l'utilisateur peut le remettre
 */
public record RapportOutput(UUID id, TypeRapport type, String typeLibelle, int annee, int periode, String periodeLibelle,
                            UUID structureId, String structure, LocalDate echeance, EtatRapport etat, Instant genereLe,
                            String remisParNom, Instant remisLe, boolean enRetard, boolean remettable) {
}
