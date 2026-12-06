package com.sodepa.erp.budgetaire.execution.application.inputs;

import org.springframework.data.domain.Pageable;

import java.util.UUID;

/** Page de l'historique d'une ligne (US-BUD-114). */
public record HistoriqueLigneInput(UUID ligneId, Pageable pageable) {
}
