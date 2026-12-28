package com.sodepa.erp.budgetaire.reallocation.application.inputs;

import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/** Réponse du demandeur à un complément demandé. */
public record CompleterReallocationInput(UUID reallocationId, String reponse, List<MultipartFile> pieces) {
}
