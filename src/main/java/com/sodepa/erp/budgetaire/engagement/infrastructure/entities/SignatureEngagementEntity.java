package com.sodepa.erp.budgetaire.engagement.infrastructure.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** Visa, signature ou refus d'une étape : nominatif et horodaté (H-13). */
@Entity
@Table(name = "budget_engagement_signature")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class SignatureEngagementEntity {

    @Id
    private UUID id;

    @Column(name = "engagement_id", nullable = false, updatable = false)
    private UUID engagementId;

    @Column(name = "cycle", nullable = false, updatable = false)
    private Integer cycle;

    @Enumerated(EnumType.STRING)
    @Column(name = "etape", nullable = false, length = 20, updatable = false)
    private EtapeSignature etape;

    @Enumerated(EnumType.STRING)
    @Column(name = "decision", nullable = false, length = 20, updatable = false)
    private DecisionSignature decision;

    @Column(name = "acteur", nullable = false, length = 100, updatable = false)
    private String acteur;

    @Column(name = "le", nullable = false, updatable = false)
    private Instant le;

    @Column(name = "motif", length = 1000, updatable = false)
    private String motif;

}
