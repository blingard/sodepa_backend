package com.sodepa.erp.budgetaire.programmation.infrastructure.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.UUID;

/** Indicateur d'une activité et sa cible pour l'année préparée. */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class IndicateurPerformance {

    @Column(name = "activite_id", nullable = false)
    private UUID activiteId;

    @Column(name = "libelle", nullable = false, length = 255)
    private String libelle;

    @Column(name = "unite", nullable = false, length = 30)
    private String unite;

    @Column(name = "cible", precision = 18, scale = 4)
    private BigDecimal cible;
}
