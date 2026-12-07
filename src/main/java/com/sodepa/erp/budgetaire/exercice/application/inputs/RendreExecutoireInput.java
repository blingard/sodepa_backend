package com.sodepa.erp.budgetaire.exercice.application.inputs;

import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;

/**
 * Décision du Directeur Général qui rend exécutoire le budget d'un exercice
 * (US-BUD-103).
 *
 * @param annee        exercice dont le budget devient exécutoire
 * @param reference    numéro de la décision, par exemple « DG-2026-087 »
 * @param dateDecision date de la décision : les crédits s'ouvrent à cette date
 * @param document     décision signée, en PDF ; archivée dans la GED
 */
public record RendreExecutoireInput(int annee, String reference, LocalDate dateDecision, MultipartFile document) {
}
