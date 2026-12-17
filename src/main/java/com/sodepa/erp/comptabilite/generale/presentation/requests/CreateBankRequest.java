package com.sodepa.erp.comptabilite.generale.presentation.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Création d'une banque partenaire. Le code est attribué par le système à la
 * création réelle, en fin de circuit.
 *
 * @param motifDoublon pourquoi maintenir la création quand une banque de même nom existe ou attend sa validation
 */
public record CreateBankRequest(
        @NotBlank @Size(max = 255) String name,
        @NotBlank String accountAccountingCode,
        @Size(max = 1000) String motifDoublon
) {
}
