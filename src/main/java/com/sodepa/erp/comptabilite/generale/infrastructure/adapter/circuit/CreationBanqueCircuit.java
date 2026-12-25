package com.sodepa.erp.comptabilite.generale.infrastructure.adapter.circuit;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.multipart.MultipartFile;

/**
 * Banque saisie à une étape de circuit. Le code est attribué par le système à
 * la création réelle ; le logo arrive par la zone d'attente des fichiers.
 */
public record CreationBanqueCircuit(
        @NotBlank @Size(max = 255) String nom,
        @NotBlank String compteComptableCode,
        MultipartFile logo
) {
}
