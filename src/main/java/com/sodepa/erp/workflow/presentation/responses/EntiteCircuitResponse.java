package com.sodepa.erp.workflow.presentation.responses;

import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDomaine;

/**
 * Ce sur quoi un circuit peut porter.
 *
 * @param domaine  domaine déduit ; {@code null} pour une valeur particulière (domaine choisi à la main)
 * @param speciale OPERATION, DOCUMENT_GED ou TOUS_TYPES
 * @param creable  une étape peut créer une entité de ce type
 * @param choisissable proposé pour un nouveau circuit (TOUS_TYPES ne l'est pas)
 * @param lanceurs un circuit sur ce type peut désigner qui le lance
 */
public record EntiteCircuitResponse(String code, String libelle, String module, WorkflowDomaine domaine,
                                    boolean speciale, boolean creable, boolean choisissable, boolean lanceurs) {
}
