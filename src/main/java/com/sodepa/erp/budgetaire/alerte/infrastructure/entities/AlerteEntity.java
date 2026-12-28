package com.sodepa.erp.budgetaire.alerte.infrastructure.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** Alerte de consommation envoyée : une seule par ligne et par seuil (US-BUD-225). */
@Entity
@Table(name = "budget_alerte")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class AlerteEntity {

    @Id
    private UUID id;

    @Column(name = "ligne_id", nullable = false, updatable = false)
    private UUID ligneId;

    @Column(name = "seuil", nullable = false, updatable = false)
    private Integer seuil;

    @Column(name = "taux", nullable = false, updatable = false)
    private Integer taux;

    @Column(name = "signalee_le", nullable = false, updatable = false)
    private Instant signaleeLe;
}
