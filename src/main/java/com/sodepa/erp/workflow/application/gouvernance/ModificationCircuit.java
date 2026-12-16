package com.sodepa.erp.workflow.application.gouvernance;

import com.sodepa.erp.workflow.presentation.requests.ModifierWorkflowDefinitionRequest;

import java.util.UUID;

/**
 * Changement demandé sur un circuit en service : soit le circuit révisé tel
 * que l'éditeur l'envoie, soit l'activation ou la désactivation d'une étape
 * ou d'un valideur. Se relit en JSON : c'est l'argument que garde la demande.
 *
 * @param circuit circuit révisé ; absent pour une bascule
 * @param etapeId étape basculée, ou étape du valideur basculé
 * @param acteurId valideur basculé ; absent pour une étape
 * @param actif   nouvel état de l'étape ou du valideur
 */
public record ModificationCircuit(
        ModifierWorkflowDefinitionRequest circuit,
        UUID etapeId,
        UUID acteurId,
        Boolean actif) {

    public static ModificationCircuit circuit(ModifierWorkflowDefinitionRequest circuit) {
        return new ModificationCircuit(circuit, null, null, null);
    }

    public static ModificationCircuit etape(UUID etapeId, boolean actif) {
        return new ModificationCircuit(null, etapeId, null, actif);
    }

    public static ModificationCircuit acteur(UUID etapeId, UUID acteurId, boolean actif) {
        return new ModificationCircuit(null, etapeId, acteurId, actif);
    }
}
