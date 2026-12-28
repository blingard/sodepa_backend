package com.sodepa.erp.budgetaire.importation.application.inputs;

import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

/**
 * Fichier de budget à analyser ou à soumettre.
 *
 * @param commentaire note de l'auteur, à la soumission seulement
 */
public record ImporterBudgetInput(UUID exerciceId, MultipartFile fichier, String commentaire) {
}
