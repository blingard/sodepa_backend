package com.sodepa.erp.budgetaire.projet.infrastructure.entities;

import com.sodepa.erp.budgetaire.projet.application.EtatProjet;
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

/** Projet de budget d'un exercice, de la consolidation à la validation interne. */
@Entity
@Table(name = "budget_projet")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class ProjetBudgetEntity {

    @Id
    private UUID id;

    @Column(name = "exercice_id", nullable = false, updatable = false)
    private UUID exerciceId;

    @Column(name = "numero", nullable = false, updatable = false)
    private int numero;

    @Enumerated(EnumType.STRING)
    @Column(name = "etat", nullable = false, length = 20)
    private EtatProjet etat;

    /** Propositions absentes à la consolidation, une par ligne. */
    @Column(name = "manquants", length = 4000, updatable = false)
    private String manquants;

    @Column(name = "consolide_par", nullable = false, length = 100, updatable = false)
    private String consolidePar;

    @Column(name = "consolide_le", nullable = false, updatable = false)
    private Instant consolideLe;

    @Column(name = "arbitre_par", length = 100)
    private String arbitrePar;

    /** Fin des débats. */
    @Column(name = "arbitre_le")
    private Instant arbitreLe;

    @Column(name = "groupe_par", length = 100)
    private String groupePar;

    @Column(name = "groupe_le")
    private Instant groupeLe;

    /** Refus du DG ; effacé par la validation suivante. */
    @Column(name = "motif_refus", length = 1000)
    private String motifRefus;

    @Column(name = "valide_par", length = 100)
    private String validePar;

    @Column(name = "valide_le")
    private Instant valideLe;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}
