package com.sodepa.erp.budgetaire.reallocation.application.inputs;

import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.UUID;

/** Réponse d'une tutelle saisie. */
public record ReponseTutelleInput(UUID reallocationId, UUID saisineId, String reference, LocalDate date,
                                  MultipartFile document) {
}
