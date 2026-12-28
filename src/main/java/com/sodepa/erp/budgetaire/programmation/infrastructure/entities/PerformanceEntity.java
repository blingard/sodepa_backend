package com.sodepa.erp.budgetaire.programmation.infrastructure.entities;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Projet de performance annuel d'un programme (US-BUD-506). */
@Entity
@Table(name = "budget_performance")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class PerformanceEntity {

    @Id
    private UUID id;

    @Column(name = "exercice_id", nullable = false, updatable = false)
    private UUID exerciceId;

    @Column(name = "programme_id", nullable = false, updatable = false)
    private UUID programmeId;

    @Column(name = "strategie", length = 4000)
    private String strategie;

    @Column(name = "objectifs", length = 4000)
    private String objectifs;

    @Column(name = "moyens", length = 4000)
    private String moyens;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Embedded
    @Builder.Default
    private CircuitDossier circuit = new CircuitDossier();

    @ElementCollection
    @CollectionTable(name = "budget_performance_indicateur", joinColumns = @JoinColumn(name = "performance_id"))
    @OrderColumn(name = "ordre")
    @Builder.Default
    private List<IndicateurPerformance> indicateurs = new ArrayList<>();
}
