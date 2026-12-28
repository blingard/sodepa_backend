package com.sodepa.erp.budgetaire.projet.application.inputs;

import org.springframework.web.multipart.MultipartFile;

/** Élément de maturation : TDR, étude, devis. */
public record JoindreMaturationInput(PropositionInput proposition, MultipartFile document) {
}
