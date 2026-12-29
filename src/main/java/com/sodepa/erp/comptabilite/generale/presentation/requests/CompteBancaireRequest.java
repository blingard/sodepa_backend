package com.sodepa.erp.comptabilite.generale.presentation.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Requête de création ou de modification d'un compte bancaire SODEPA (M36).
 */
public record CompteBancaireRequest(
        @NotBlank(message = "Le numéro de compte bancaire est obligatoire")
        @Size(max = 64, message = "Le numéro de compte ne peut dépasser 64 caractères")
        String numeroCompte,

        @Size(max = 120, message = "Le RIB complet ne peut dépasser 120 caractères")
        String ribComplet,

        @Size(max = 64, message = "L'IBAN ne peut dépasser 64 caractères")
        String iban,

        @NotBlank(message = "L'agence domiciliataire est obligatoire")
        @Size(max = 160, message = "L'agence ne peut dépasser 160 caractères")
        String agence,

        @NotBlank(message = "Le titulaire du compte est obligatoire")
        @Size(max = 200, message = "Le titulaire ne peut dépasser 200 caractères")
        String titulaire,

        @Size(max = 500, message = "La liste des signataires ne peut dépasser 500 caractères")
        String signataires,

        @Size(max = 40, message = "Le code d'unité organisationnelle ne peut dépasser 40 caractères")
        String uniteOrganisationnelleCode,

        @NotBlank(message = "Le compte comptable OHADA (ex: 5211) est obligatoire")
        @Size(max = 20, message = "Le code compte comptable ne peut dépasser 20 caractères")
        String compteComptableCode,

        @Size(max = 10, message = "La devise ne peut dépasser 10 caractères")
        String devise,

        @Size(max = 300, message = "Les informations de chéquiers ne peuvent dépasser 300 caractères")
        String chequiersInfo,

        Boolean actif
) {}
