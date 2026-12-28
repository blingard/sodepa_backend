package com.sodepa.erp.budgetaire.reallocation.infrastructure.entities;

import com.sodepa.erp.budgetaire.reallocation.application.ActionReallocation;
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
import org.hibernate.annotations.Immutable;

import java.time.Instant;
import java.util.UUID;

/** Une action sur une demande, nominative et horodatée. Une étape ne se modifie ni ne s'efface. */
@Entity
@Immutable
@Table(name = "budget_reallocation_etape")
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EtapeReallocationEntity {

    @Id
    private UUID id;

    @Column(name = "reallocation_id", nullable = false, updatable = false)
    private UUID reallocationId;

    @Column(name = "rang", nullable = false, updatable = false)
    private Integer rang;

    @Column(name = "cycle", nullable = false, updatable = false)
    private Integer cycle;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 30, updatable = false)
    private ActionReallocation action;

    /** Nul pour une action de l'ERP lui-même : la relance du comité. */
    @Column(name = "acteur", length = 100, updatable = false)
    private String acteur;

    @Column(name = "le", nullable = false, updatable = false)
    private Instant le;

    @Column(name = "commentaire", length = 4000, updatable = false)
    private String commentaire;
}
