package com.sodepa.erp.budgetaire.projet.infrastructure.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/** Proposition additionnée dans une ligne du projet. */
@Entity
@Table(name = "budget_projet_origine")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class OrigineProjetEntity {

    @Id
    private UUID id;

    @Column(name = "projet_ligne_id", nullable = false, updatable = false)
    private UUID projetLigneId;

    @Column(name = "proposition_id", nullable = false, updatable = false)
    private UUID propositionId;

    @Column(name = "montant", nullable = false, updatable = false)
    private long montant;

    @Column(name = "justification", length = 1000, updatable = false)
    private String justification;
}
