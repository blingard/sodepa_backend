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

/** Cadre de dépenses à moyen terme d'un programme, révisé pour une campagne (US-BUD-505). */
@Entity
@Table(name = "budget_cdmt")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class CdmtEntity {

    @Id
    private UUID id;

    /** Première des trois années. */
    @Column(name = "exercice_id", nullable = false, updatable = false)
    private UUID exerciceId;

    @Column(name = "programme_id", nullable = false, updatable = false)
    private UUID programmeId;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Embedded
    @Builder.Default
    private CircuitDossier circuit = new CircuitDossier();

    @ElementCollection
    @CollectionTable(name = "budget_cdmt_montant", joinColumns = @JoinColumn(name = "cdmt_id"))
    @Builder.Default
    private List<MontantCdmt> montants = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "budget_cdmt_indicateur", joinColumns = @JoinColumn(name = "cdmt_id"))
    @OrderColumn(name = "ordre")
    @Builder.Default
    private List<IndicateurCdmt> indicateurs = new ArrayList<>();
}
