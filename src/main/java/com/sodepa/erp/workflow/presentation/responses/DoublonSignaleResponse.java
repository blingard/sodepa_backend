package com.sodepa.erp.workflow.presentation.responses;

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
}
