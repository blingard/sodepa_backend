package com.sodepa.erp.budgetaire.rapport.infrastructure.entities;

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
import java.time.LocalDate;
import java.util.UUID;

/** Rapport d'une période : d'abord vivant, puis figé à sa remise (F-BUD-020). */
@Entity
@Table(name = "budget_rapport")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class RapportEntity {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20, updatable = false)
    private TypeRapport type;

    @Column(name = "exercice_id", nullable = false, updatable = false)
    private UUID exerciceId;

    /** Mois (1 à 12) ou trimestre (1 à 4). */
    @Column(name = "periode", nullable = false, updatable = false)
    private Integer periode;

    /** Nulle pour un rapport de toute la SODEPA. */
    @Column(name = "structure_id", updatable = false)
    private UUID structureId;

    /** Dernier jour pour le remettre ; nul quand la procédure n'en fixe pas. */
    @Column(name = "echeance", updatable = false)
    private LocalDate echeance;

    @Enumerated(EnumType.STRING)
    @Column(name = "etat", nullable = false, length = 20)
    private EtatRapport etat;

    @Column(name = "genere_par", nullable = false, length = 100, updatable = false)
    private String generePar;

    @Column(name = "genere_le", nullable = false, updatable = false)
    private Instant genereLe;

    @Column(name = "rappel_le")
    private Instant rappelLe;

    @Column(name = "remis_par", length = 100)
    private String remisPar;

    @Column(name = "remis_le")
    private Instant remisLe;

    /** Contenu remis, en JSON. */
    @Column(name = "contenu", columnDefinition = "text")
    private String contenu;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}
