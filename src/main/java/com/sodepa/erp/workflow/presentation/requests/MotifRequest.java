package com.sodepa.erp.workflow.presentation.requests;

import jakarta.validation.constraints.Size;

/**
 * Motif d'une action d'administration sur une instance, versé à son historique.
 *
 * @param motif texte libre ; exigé pour une suspension
 */
public record MotifRequest(@Size(max = 1000) String motif) {
}
