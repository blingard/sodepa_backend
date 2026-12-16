package com.sodepa.erp.comptabilite.generale.infrastructure.adapter.circuit;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.multipart.MultipartFile;

/**
 * Formulaire de création d'une banque par une étape de circuit : celui de
 * l'API ({@code CreateBankRequest}), avec son logo, qui y voyage à part.
 *
 * <p>Le logo est facultatif, comme à la soumission. Le moteur le dépose avec
 * la saisie et le remet à la création ; il n'est jamais lu depuis les données.</p>
 */
public record CreationBanqueCircuit(
        @NotBlank @Size(max = 20) String code,
        @NotBlank @Size(max = 255) String nom,
        @NotBlank String compteComptableCode,
        MultipartFile logo
) {
}
