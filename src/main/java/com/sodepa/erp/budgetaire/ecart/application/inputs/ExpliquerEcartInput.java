package com.sodepa.erp.budgetaire.ecart.application.inputs;

import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/** @param pieces justificatifs ajoutés à ceux déjà joints ; facultatifs */
public record ExpliquerEcartInput(Integer annee, Integer mois, UUID ligneId, String cause, List<MultipartFile> pieces) {
}
