package com.sodepa.erp.budgetaire.campagne.application.inputs;

import org.springframework.web.multipart.MultipartFile;

/** @param document facultatif si une observation dit ce qui a été fait */
public record DeposerLivrableInput(Integer annee, int numero, String observation, MultipartFile document) {
}
