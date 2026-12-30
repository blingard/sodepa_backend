package com.sodepa.erp.budgetaire.projet.infrastructure.entities;

import com.sodepa.erp.budgetaire.programmation.infrastructure.entities.CircuitDossier;
import com.sodepa.erp.budgetaire.projet.application.TypeProposition;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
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

import java.util.UUID;

/** PPA budgétisé d'un programme, ou avant-projet de budget d'une unité (US-BUD-507, US-BUD-508). */
@Entity
@Table(name = "budget_proposition")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class PropositionEntity {

    @Id
    private UUID id;

    @Column(name = "exercice_id", nullable = false, updatable = false)
    private UUID exerciceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20, updatable = false)
    private TypeProposition type;

    /** Seulement pour un PPA. */
    @Column(name = "programme_id", updatable = false)
    private UUID programmeId;

    /** Seulement pour un avant-projet. */
    @Column(name = "structure_id", updatable = false)
    private UUID structureId;

    /** Pourquoi le programme n'a rien à budgétiser ; nul pour une proposition chiffrée (#278). */
    @Column(name = "sans_objet_motif", length = 1000)
    private String sansObjetMotif;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Embedded
    @Builder.Default
    private CircuitDossier circuit = new CircuitDossier();

    /** Programme ou structure que la proposition concerne. */
    public UUID objetId() {
        return type == TypeProposition.PPA ? programmeId : structureId;
    }
}
