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

import java.time.Instant;
import java.util.UUID;

/** Arbitrage d'une ligne ; aucun ne s'efface. */
@Entity
@Table(name = "budget_projet_arbitrage")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class ArbitrageEntity {

    @Id
    private UUID id;

    @Column(name = "projet_ligne_id", nullable = false, updatable = false)
    private UUID projetLigneId;

    @Column(name = "avant", nullable = false, updatable = false)
    private long avant;

    @Column(name = "apres", nullable = false, updatable = false)
    private long apres;

    @Column(name = "commentaire", nullable = false, length = 1000, updatable = false)
    private String commentaire;

    @Column(name = "arbitre_par", nullable = false, length = 100, updatable = false)
    private String arbitrePar;

    @Column(name = "arbitre_le", nullable = false, updatable = false)
    private Instant arbitreLe;
}
