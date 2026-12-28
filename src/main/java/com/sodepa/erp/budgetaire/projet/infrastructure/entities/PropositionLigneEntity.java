package com.sodepa.erp.budgetaire.projet.infrastructure.entities;

import com.sodepa.erp.budgetaire.projet.application.VoletBudget;
import jakarta.persistence.Column;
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

import java.time.Instant;
import java.util.UUID;

/** Montant proposé pour une structure, un élément et une nature, avec ce que l'exercice en cours en dit (US-BUD-509). */
@Entity
@Table(name = "budget_proposition_ligne")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class PropositionLigneEntity {

    @Id
    private UUID id;

    @Column(name = "proposition_id", nullable = false, updatable = false)
    private UUID propositionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "volet", nullable = false, length = 20)
    private VoletBudget volet;

    @Column(name = "structure_id", nullable = false)
    private UUID structureId;

    @Column(name = "element_id", nullable = false)
    private UUID elementId;

    @Column(name = "nature_id", nullable = false)
    private UUID natureId;

    @Column(name = "source_id")
    private UUID sourceId;

    @Column(name = "montant", nullable = false)
    private long montant;

    @Column(name = "justification", length = 1000)
    private String justification;

    /** Crédit ouvert de l'exercice en cours, à la reprise. */
    @Column(name = "credit_precedent")
    private Long creditPrecedent;

    @Column(name = "engage_precedent")
    private Long engagePrecedent;

    /** Liquidé, ou recettes des douze derniers mois. */
    @Column(name = "realise_precedent")
    private Long realisePrecedent;

    @Column(name = "saisie_par", nullable = false, length = 100)
    private String saisiePar;

    @Column(name = "saisie_le", nullable = false)
    private Instant saisieLe;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}
