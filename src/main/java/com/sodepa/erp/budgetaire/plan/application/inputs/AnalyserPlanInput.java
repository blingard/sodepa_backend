package com.sodepa.erp.budgetaire.plan.application.inputs;

import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;

/**
 * Analyse à blanc d'un fichier de plan.
 *
 * @param fichier   classeur au modèle de l'ERP
 * @param dateEffet date d'effet envisagée ; à défaut, le 1er janvier de l'année suivante
 */
public record AnalyserPlanInput(MultipartFile fichier, LocalDate dateEffet) {
}
