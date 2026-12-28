package com.sodepa.erp.budgetaire.projet.infrastructure.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

/** Ligne du projet : proposé, arbitré, retenu (US-BUD-511). */
@Entity
@Table(name = "budget_projet_ligne")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class ProjetLigneEntity {

    @Id
    private UUID id;

    @Column(name = "projet_id", nullable = false, updatable = false)
    private UUID projetId;

    @Column(name = "structure_id", nullable = false, updatable = false)
    private UUID structureId;

    @Column(name = "element_id", nullable = false, updatable = false)
    private UUID elementId;

    @Column(name = "nature_id", nullable = false, updatable = false)
    private UUID natureId;

    @Column(name = "source_id")
    private UUID sourceId;

    /** Somme des propositions. */
    @Column(name = "propose", nullable = false, updatable = false)
    private long propose;

    /** Dernier arbitrage ; nul si la proposition n'a pas été touchée. */
    @Column(name = "arbitre")
    private Long arbitre;

    /** Nul jusqu'à la fin des débats. */
    @Column(name = "retenu")
    private Long retenu;

    @Column(name = "commentaire", length = 1000)
    private String commentaire;

    @Column(name = "arbitre_par", length = 100)
    private String arbitrePar;

    @Column(name = "arbitre_le")
    private Instant arbitreLe;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    /** Montant en vigueur dans les débats. */
    public long actuel() {
        return arbitre == null ? propose : arbitre;
    }
}
