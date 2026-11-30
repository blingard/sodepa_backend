package com.sodepa.erp.budgetaire.parametre.infrastructure.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Une valeur d'un paramètre, en vigueur à partir de sa date d'effet
 * (RG-BUD-034).
 *
 * <p>
 * Une valeur ne se modifie jamais : changer un seuil, c'est en programmer une
 * nouvelle, datée. La valeur appliquée à une opération est la dernière dont la
 * date d'effet ne dépasse pas la date de l'opération ; une opération passée
 * garde donc toujours l'ancienne valeur. Seule une valeur pas encore en
 * vigueur peut être annulée, et la ligne reste pour l'historique.
 * </p>
 *
 * <p>
 * Le schéma est porté par le changelog 37.0, avec un index unique partiel :
 * deux valeurs non annulées d'un même paramètre ne partagent pas une date.
 * </p>
 */
@Entity
@Table(name = "budget_parametre_valeur")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class ValeurParametreEntity {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 60, updatable = false)
    private CodeParametre code;

    @Column(nullable = false, precision = 18, scale = 4, updatable = false)
    private BigDecimal valeur;

    @Column(name = "date_effet", nullable = false, updatable = false)
    private LocalDate dateEffet;

    /** Note de service, décision ou texte qui fonde la valeur. */
    @Column(name = "acte_reference", nullable = false, length = 500, updatable = false)
    private String acteReference;

    @Column(nullable = false)
    private boolean annulee;

    @Column(name = "motif_annulation", length = 1000)
    private String motifAnnulation;

    /** Demande maker-checker qui a créé la valeur ; absente pour les valeurs initiales. */
    @Column(name = "demande_id", updatable = false)
    private UUID demandeId;

    @Column(name = "cree_par", nullable = false, length = 100, updatable = false)
    private String creePar;

    @Column(name = "cree_le", nullable = false, updatable = false)
    private Instant creeLe;

    @Column(name = "valide_par", nullable = false, length = 100, updatable = false)
    private String validePar;

    @Column(name = "valide_le", nullable = false, updatable = false)
    private Instant valideLe;

    @Column(name = "annulee_par", length = 100)
    private String annuleePar;

    @Column(name = "annulee_le")
    private Instant annuleeLe;

    @Version
    @Column(nullable = false)
    private Long version;
}
