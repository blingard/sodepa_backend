package com.sodepa.erp.workflow.presentation.responses;

import com.sodepa.erp.share.MakerCheckerRequestEntity;

import java.util.List;
import java.util.Map;

/**
 * Doublon probable que l'auteur a maintenu : son motif et ce qui ressemblait,
 * pour que chaque valideur tranche en connaissance de cause.
 *
 * @param motif         motif donné par l'auteur
 * @param ressemblances fiches ou demandes ressemblantes : origine, type, id, libelle, instanceId
 */
public record DoublonSignaleResponse(String motif, List<Map<String, Object>> ressemblances) {

    /**
     * Le doublon que l'auteur a maintenu en soumettant cette demande ;
     * {@code null} s'il n'en a signalé aucun. C'est ce que montrent les files
     * de demandes en attente, sous la même forme que les tâches de circuit.
     */
    public static DoublonSignaleResponse depuis(MakerCheckerRequestEntity demande) {
        if (demande == null || demande.getMotifDoublon() == null || demande.getMotifDoublon().isBlank()) {
            return null;
        }
        return new DoublonSignaleResponse(demande.getMotifDoublon(),
                demande.getRessemblances() != null ? demande.getRessemblances() : List.of());
    }
}
