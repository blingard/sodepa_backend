package com.sodepa.erp.tresorerie.caisses.presentation.requests;

import com.sodepa.erp.tresorerie.caisses.infrastructure.entities.TypeCaisse;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Requête de création ou de modification d'une fiche de caisse SODEPA (M37).
 */
public record CaisseRequest(
        @NotBlank(message = "Le code de la caisse est obligatoire")
        @Size(max = 40, message = "Le code ne peut dépasser 40 caractères")
        String code,

        @NotBlank(message = "Le libellé de la caisse est obligatoire")
        @Size(max = 160, message = "Le libellé ne peut dépasser 160 caractères")
        String libelle,

        @NotNull(message = "Le type de caisse (A, B ou Centrale) est obligatoire")
        TypeCaisse typeCaisse,

        @NotBlank(message = "Le code d'unité organisationnelle est obligatoire")
        @Size(max = 40, message = "Le code d'unité ne peut dépasser 40 caractères")
        String uniteOrganisationnelleCode,

        @Size(max = 160, message = "Le nom de l'unité ne peut dépasser 160 caractères")
        String uniteOrganisationnelleNom,

        @NotBlank(message = "Le compte comptable OHADA (ex: 5711) est obligatoire")
        @Size(max = 20, message = "Le compte comptable ne peut dépasser 20 caractères")
        String compteComptableCode,

        @Size(max = 10, message = "La devise ne peut dépasser 10 caractères")
        String devise,

        @NotNull(message = "Le fonds de caisse est obligatoire")
        @DecimalMin(value = "0", message = "Le fonds de caisse ne peut être négatif")
        BigDecimal fondsDeCaisseFcfa,

        @NotNull(message = "Le plafond d'encaisse est obligatoire")
        @DecimalMin(value = "0", message = "Le plafond d'encaisse ne peut être négatif")
        BigDecimal plafondEncaisseFcfa,

        @NotNull(message = "Le plafond de dépense unitaire est obligatoire")
        @DecimalMin(value = "0", message = "Le plafond de dépense unitaire ne peut être négatif")
        BigDecimal plafondDepenseUnitaireFcfa,

        @DecimalMin(value = "0", message = "Le solde actuel ne peut être négatif")
        BigDecimal soldeActuelFcfa,

        @NotBlank(message = "Le caissier titulaire est obligatoire")
        @Size(max = 160, message = "Le nom du caissier titulaire ne peut dépasser 160 caractères")
        String caissierTitulaireNom,

        @Size(max = 50, message = "Le matricule du caissier titulaire ne peut dépasser 50 caractères")
        String caissierTitulaireMatricule,

        @Size(max = 160, message = "Le nom du caissier suppléant ne peut dépasser 160 caractères")
        String caissierSuppleantNom,

        @Size(max = 50, message = "Le matricule du caissier suppléant ne peut dépasser 50 caractères")
        String caissierSuppleantMatricule,

        UUID regieId,

        Boolean actif
) {}
