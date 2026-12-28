package com.sodepa.erp.budgetaire.engagement.infrastructure.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/** Part d'un marché à engager sur un exercice suivant (H-11). */
@Entity
@Table(name = "budget_engagement_reprise")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class RepriseEngagementEntity {

    @Id
    private UUID id;

    @Column(name = "engagement_id", nullable = false, updatable = false)
    private UUID engagementId;

    @Column(name = "annee", nullable = false, updatable = false)
    private Integer annee;

    @Column(name = "montant", nullable = false, updatable = false)
    private Long montant;

    /** Bon établi l'année venue. */
    @Column(name = "repris_par_id")
    private UUID reprisParId;
}
