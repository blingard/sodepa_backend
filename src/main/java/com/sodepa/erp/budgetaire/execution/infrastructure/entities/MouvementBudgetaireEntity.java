package com.sodepa.erp.budgetaire.execution.infrastructure.entities;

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

import java.util.UUID;

/**
 * Mouvement du journal d'une ligne (F-BUD-029) : un compteur, un montant signé.
 *
 * <p>
 * Jamais modifié ni supprimé (RG-BUD-032) : une erreur se corrige par un
 * mouvement inverse. Le disponible après le mouvement est figé ici, calculé
 * sous le verrou de la ligne : l'historique (US-BUD-114) l'affiche sans le
 * recalculer.
 * </p>
 */
@Entity
@Immutable
@Table(name = "budget_mouvement")
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MouvementBudgetaireEntity {

    @Id
    private UUID id;

    @Column(name = "operation_id", nullable = false, updatable = false)
    private UUID operationId;

    /** Ordre du mouvement dans son opération. */
    @Column(nullable = false, updatable = false)
    private Integer rang;

    @Column(name = "ligne_id", nullable = false, updatable = false)
    private UUID ligneId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30, updatable = false)
    private TypeMouvement type;

    /** FCFA, signé. */
    @Column(nullable = false, updatable = false)
    private Long montant;

    /**
     * Visa ou engagement dont ce mouvement fait varier le solde : une mise de
     * côté ou un engagement se désigne lui-même, une libération son visa, un
     * désengagement son engagement. Nul pour une ouverture.
     */
    @Column(name = "operation_origine_id", updatable = false)
    private UUID operationOrigineId;

    @Column(name = "disponible_apres", nullable = false, updatable = false)
    private Long disponibleApres;
}
