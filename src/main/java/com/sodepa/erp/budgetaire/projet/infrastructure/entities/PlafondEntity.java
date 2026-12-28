package com.sodepa.erp.budgetaire.projet.infrastructure.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** Plafond de dépenses d'un programme ou d'une unité. */
@Entity
@Table(name = "budget_plafond")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class PlafondEntity {

    @Id
    private UUID id;

    @Column(name = "exercice_id", nullable = false, updatable = false)
    private UUID exerciceId;

    @Column(name = "programme_id", updatable = false)
    private UUID programmeId;

    @Column(name = "structure_id", updatable = false)
    private UUID structureId;

    @Column(name = "montant", nullable = false)
    private long montant;

    @Column(name = "fixe_par", nullable = false, length = 100)
    private String fixePar;

    @Column(name = "fixe_le", nullable = false)
    private Instant fixeLe;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}
