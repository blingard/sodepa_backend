package com.sodepa.erp.budgetaire.cloture.infrastructure.entities;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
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
import org.hibernate.annotations.BatchSize;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Report d'un reste sur l'exercice suivant, proposé par le chef du budget et décidé par le DG (US-BUD-408). */
@Entity
@Table(name = "budget_report")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class ReportEntity {

    @Id
    private UUID id;

    /** Exercice qui se clôt. */
    @Column(name = "exercice_id", nullable = false, updatable = false)
    private UUID exerciceId;

    @Column(name = "engagement_id", nullable = false, updatable = false)
    private UUID engagementId;

    @Enumerated(EnumType.STRING)
    @Column(name = "nature", nullable = false, length = 20, updatable = false)
    private NatureReport nature;

    /** Reste à la proposition, puis montant reporté à la décision. */
    @Column(name = "montant", nullable = false)
    private Long montant;

    @Enumerated(EnumType.STRING)
    @Column(name = "etat", nullable = false, length = 20)
    private EtatReport etat;

    @Column(name = "propose_par", nullable = false, length = 100, updatable = false)
    private String proposePar;

    @Column(name = "propose_le", nullable = false, updatable = false)
    private Instant proposeLe;

    @Column(name = "decide_par", length = 100)
    private String decidePar;

    @Column(name = "decide_le")
    private Instant decideLe;

    @Column(name = "motif_refus", length = 1000)
    private String motifRefus;

    /** Bon établi sur l'exercice suivant. */
    @Column(name = "engagement_reporte_id")
    private UUID engagementReporteId;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    /** Vide pour un reste à payer. */
    @Builder.Default
    /** Lues par lots : un état de clôture parcourt des milliers de pièces. */
    @BatchSize(size = 200)
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "budget_report_ligne", joinColumns = @JoinColumn(name = "report_id"))
    @OrderColumn(name = "rang")
    private List<LigneReport> lignes = new ArrayList<>();
}
