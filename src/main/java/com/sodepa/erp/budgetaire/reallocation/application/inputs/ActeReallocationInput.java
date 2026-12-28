package com.sodepa.erp.budgetaire.reallocation.application.inputs;

import com.sodepa.erp.budgetaire.reallocation.application.Tutelle;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Acte venu de l'extérieur, joint au dossier : résolution du CA, courrier à une tutelle.
 *
 * @param tutelle nulle pour une résolution
 */
public record ActeReallocationInput(UUID reallocationId, Tutelle tutelle, String reference, LocalDate date,
                                    MultipartFile document) {
}
