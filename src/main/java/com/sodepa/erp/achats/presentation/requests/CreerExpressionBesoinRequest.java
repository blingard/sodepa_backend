package com.sodepa.erp.achats.presentation.requests;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.*;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Objet de transfert de données (DTO / Requête) pour l'opération `CreerExpressionBesoinRequest` dans l'ERP SODEPA.
 * Encapsule les paramètres requis avec leurs règles de validation.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreerExpressionBesoinRequest {

    /**
     * Identifiant de l'employé initiateur de la demande dans le cadre des opérations SODEPA.
     */
    private UUID demandeurId;

    /**
     * Nom ou désignation textuelle de demandeur pour l'affichage et la traçabilité.
     */
    @Size(max = 100, message = "ASKER_NAME_REQUIRED_MAX_LENGTH_100")
    private String demandeurNom;

    /**
     * Identifiant unique technique (UUID) de l'élément uniteorganisationnelle associé.
     */
    @NotNull(message = "UNITE_ORGANISATIONNELLE_ID_REQUIRED")
    private UUID uniteOrganisationnelleId;

    /**
     * Nom ou désignation textuelle de structure pour l'affichage et la traçabilité.
     */
    @Size(max = 100, message = "ORGANIZATIONAL_UNIT_NAME_REQUIRED_MAX_LENGTH_100")
    private String structureNom;

    /**
     * Motif justificatif de l'opération ou de la décision dans le cadre des opérations SODEPA.
     */
    @Size(max = 100, min = 10, message = "REASON_REQUIRED_MIN_LENGTH_10_MAX_LENGTH_100")
    private String motif;

    /** Référence de la ligne choisie, écrite par le serveur : jamais saisie (US-BUD-241). */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String ligneBudgetaireImputation;

    /**
     * Ligne budgétaire choisie dans {@code GET /api/budget/lignes/imputables} :
     * elle doit être ouverte à la dépense.
     */
    private java.util.UUID ligneBudgetaireId;

    /**
     * Champ lignes : lignes utilisé pour le pilotage et le suivi dans CreerExpressionBesoinRequest.
     */
    @NotEmpty(message = "LINES_REQUIRED")
    private List<LigneExpressionBesoinRequest> lignes;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class LigneExpressionBesoinRequest {
    /**
     * Désignation complète du produit, service ou élément dans le cadre des opérations SODEPA.
     */
        @Size(max = 100, min = 10, message = "DESIGNATION_REQUIRED_MIN_LENGTH_10_MAX_LENGTH_100")
        private String designation;

    /**
     * Champ specificationsTechniques : specifications techniques utilisé pour le pilotage et le suivi dans CreerExpressionBesoinRequest.
     */
        @Size(max = 100, min = 10, message = "TECHNICAL_SPECIFICATIONS_REQUIRED_MIN_LENGTH_10_MAX_LENGTH_100")
        private String specificationsTechniques;

    /**
     * Quantité ou volume exprimé dans l'unité de mesure de référence dans le cadre des opérations SODEPA.
     */
        @Positive(message = "QUANTITY_REQUIRED_POSITIVE")
        private BigDecimal quantite;

    /**
     * Unité de mesure réglementaire dans le cadre des opérations SODEPA.
     */
        @Size(min = 1, max = 30, message = "UNIT_OF_MEASURE_LENGTH_1_TO_30")
        private String uniteMesure;

    /**
     * Valeur financière (prix unitaire estime) exprimée en Francs CFA (XAF).
     */
        @Positive(message = "ESTIMATED_UNIT_PRICE_REQUIRED_POSITIVE")
        private BigDecimal prixUnitaireEstime;
    }

    /**
     * Pourquoi maintenir la création quand la même unité a déjà demandé l'un de ces articles cette année. Le numéro ({@code EB-AAAA-NNNN}) n'est jamais saisi : il est attribué à la création réelle.
     */
    @jakarta.validation.constraints.Size(max = 1000, message = "Le motif ne doit pas dépasser 1 000 caractères.")
    private String motifDoublon;
}
