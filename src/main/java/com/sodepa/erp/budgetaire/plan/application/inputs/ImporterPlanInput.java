package com.sodepa.erp.budgetaire.plan.application.inputs;

import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;

/**
 * Import d'une version signée du plan de codification.
 *
 * @param fichier       classeur au modèle de l'ERP
 * @param document      plan signé par le DG, en PDF
 * @param reference     référence de l'acte de signature
 * @param dateSignature date de signature
 * @param dateEffet     date d'effet de la version
 */
public record ImporterPlanInput(MultipartFile fichier, MultipartFile document, String reference,
                                LocalDate dateSignature, LocalDate dateEffet) {
}
