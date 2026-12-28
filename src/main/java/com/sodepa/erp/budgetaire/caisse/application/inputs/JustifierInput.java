package com.sodepa.erp.budgetaire.caisse.application.inputs;

import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/** @param depenses dépenses réelles, sur les lignes qui les portent */
public record JustifierInput(UUID engagementId, String reference, List<ImputationLigne> depenses,
                             MultipartFile document) {
}
