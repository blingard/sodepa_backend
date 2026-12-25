package com.sodepa.erp.comptabilite.generale.application.inputs;

import jakarta.validation.constraints.NotBlank;
import org.springframework.web.multipart.MultipartFile;

/**
 * Création d'une banque partenaire (couche applicative). Le code est attribué
 * à la création réelle.
 *
 * @param logo         logo de la banque ; facultatif
 * @param motifDoublon motif qui maintient la création malgré une banque de même nom
 */
public record CreateBankInput(
        @NotBlank String name,
        @NotBlank String accountAccountingCode,
        MultipartFile logo,
        String motifDoublon
) {
}
