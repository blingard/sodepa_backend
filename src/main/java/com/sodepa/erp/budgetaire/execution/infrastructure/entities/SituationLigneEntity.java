package com.sodepa.erp.budgetaire.execution.infrastructure.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import com.sodepa.erp.budgetaire.ligne.application.SituationLigne;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

import java.util.UUID;

/**
 * Compteurs d'une ligne, somme de ses mouvements (RG-BUD-024).
 *
 * <p>
 * Tenus dans la même transaction que les mouvements, sous un verrou de ligne
 * ({@code SELECT … FOR UPDATE}) : deux opérations simultanées sur la même
 * ligne passent l'une après l'autre, et la seconde voit ce que la première a
 * consommé (RNF-01). Seul {@code ExecutionBudgetaireAdapter} les écrit, par
 * requête native ; l'entité ne sert qu'à les lire, d'où {@code @Immutable}.
 * </p>
 *
 * <p>
 * Une ligne sans mouvement n'a pas forcément de situation : elle est créée au
 * premier mouvement, et une ligne sans situation a tous ses compteurs à zéro.
 * </p>
 */
@Entity
@Immutable
@Table(name = "budget_ligne_situation")
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SituationLigneEntity {

    @Id
    @Column(name = "ligne_id")
    private UUID ligneId;

    @Column(name = "credit_ouvert", nullable = false)
    private Long creditOuvert;

    @Column(name = "mis_de_cote", nullable = false)
    private Long misDeCote;

    @Column(nullable = false)
    private Long engage;

    @Column(nullable = false)
    private Long liquide;

    @Column(nullable = false)
    private Long paye;

    /** Recettes imputées (ligne de produits, US-BUD-401). */
    @Column(nullable = false)
    private Long realise;

    /** Les montants de la ligne, le disponible calculé par RG-BUD-024. */
    public SituationLigne versSituation(long creditInitial) {
        return SituationLigne.de(creditInitial, creditOuvert, misDeCote, engage, liquide, paye);
    }
}
