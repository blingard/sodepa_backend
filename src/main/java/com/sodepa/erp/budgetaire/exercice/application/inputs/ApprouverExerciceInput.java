package com.sodepa.erp.budgetaire.exercice.application.inputs;

import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;

/**
 * Enregistrement de la résolution du CA qui approuve le budget d'un exercice
 * (US-BUD-102).
 *
 * @param annee          exercice dont le budget est approuvé
 * @param reference      numéro de la résolution, par exemple « RES-CA-2026-12 »
 * @param dateResolution date de la résolution
 * @param document       résolution signée, en PDF ; archivée dans la GED dès la soumission
 */
public record ApprouverExerciceInput(int annee, String reference, LocalDate dateResolution, MultipartFile document) {
}
