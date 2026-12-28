package com.sodepa.erp.budgetaire.campagne.infrastructure.entities;

import com.sodepa.erp.budgetaire.campagne.application.EtatActe;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Groupe de travail de la campagne et la décision qui le crée (US-BUD-503). */
@Entity
@Table(name = "budget_groupe_travail")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class GroupeTravailEntity {

    @Id
    private UUID id;

    @Column(name = "exercice_id", nullable = false, updatable = false)
    private UUID exerciceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "etat", nullable = false, length = 20)
    private EtatActe etat;

    @Column(name = "motif_refus", length = 1000)
    private String motifRefus;

    @Column(name = "prepare_par", nullable = false, length = 100)
    private String preparePar;

    @Column(name = "prepare_le", nullable = false)
    private Instant prepareLe;

    @Column(name = "soumis_par", length = 100)
    private String soumisPar;

    @Column(name = "soumis_le")
    private Instant soumisLe;

    @Column(name = "decision_reference", length = 50)
    private String decisionReference;

    @Column(name = "signe_par", length = 100)
    private String signePar;

    @Column(name = "signe_le")
    private Instant signeLe;

    @Column(name = "decision_document_id")
    private UUID decisionDocumentId;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @ElementCollection
    @CollectionTable(name = "budget_groupe_membre", joinColumns = @JoinColumn(name = "groupe_id"))
    @Builder.Default
    private List<MembreGroupe> membres = new ArrayList<>();
}
