package com.sodepa.erp.workflow.application.creation;

import com.sodepa.erp.workflow.presentation.responses.ChampModifiableResponse;

import java.util.List;
import java.util.UUID;

/**
 * Champs de métadonnées que les types de document rattachés à un circuit
 * déclarent dans leur schéma. Fourni par la GED.
 */
public interface ChampsDocumentGed {

    List<ChampModifiableResponse> champsDuCircuit(UUID circuitId);
}
