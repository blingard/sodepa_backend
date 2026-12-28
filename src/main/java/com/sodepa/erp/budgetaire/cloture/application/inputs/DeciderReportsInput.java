package com.sodepa.erp.budgetaire.cloture.application.inputs;

import java.util.List;
import java.util.UUID;

/** @param motif obligatoire pour un refus */
public record DeciderReportsInput(Integer annee, List<UUID> reportIds, boolean accepter, String motif) {
}
