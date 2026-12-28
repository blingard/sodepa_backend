package com.sodepa.erp.budgetaire.execution.infrastructure.repo;

import com.sodepa.erp.budgetaire.execution.infrastructure.entities.MouvementBudgetaireEntity;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeMouvement;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface MouvementBudgetaireRepository extends JpaRepository<MouvementBudgetaireEntity, UUID> {

    String LIQUIDATION = "com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeMouvement.LIQUIDATION";
    String PAIEMENT = "com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeMouvement.PAIEMENT";

    List<MouvementBudgetaireEntity> findByOperationIdOrderByRang(UUID operationId);

    /**
     * Solde d'un visa ou d'un engagement, ligne par ligne : la somme des
     * mouvements qui le désignent, pour les types donnés. Ne se lit fiablement
     * que sous le verrou des lignes.
     */
    @Query("select m.ligneId as ligneId, sum(m.montant) as solde from MouvementBudgetaireEntity m "
            + "where m.operationOrigineId = :origine and m.type in :types group by m.ligneId")
    List<SoldeLigne> soldes(@Param("origine") UUID origine, @Param("types") Collection<TypeMouvement> types);

    /**
     * Journal d'une ligne, du plus récent au plus ancien : par date
     * d'enregistrement de l'opération, puis du dernier mouvement d'une
     * opération au premier. C'est l'ordre dans lequel les disponibles après
     * opération ont été calculés (US-BUD-114).
     */
    @Query(value = "select m from MouvementBudgetaireEntity m, OperationBudgetaireEntity o "
            + "where o.id = m.operationId and m.ligneId = :ligne "
            + "order by o.numero desc, m.rang desc",
            countQuery = "select count(m) from MouvementBudgetaireEntity m where m.ligneId = :ligne")
    Page<MouvementBudgetaireEntity> historique(@Param("ligne") UUID ligneId, Pageable pageable);

    long countByLigneId(UUID ligneId);

    /** Total d'un type de mouvement sur une période, tous exercices : le mois de la caisse et de la comptabilité. */
    @Query("select coalesce(sum(m.montant), 0L) from MouvementBudgetaireEntity m"
            + " join OperationBudgetaireEntity o on o.id = m.operationId"
            + " where m.type = :type and o.dateOperation between :debut and :fin")
    long totalDuMois(@Param("type") TypeMouvement type, @Param("debut") LocalDate debut, @Param("fin") LocalDate fin);

    /** Liquidé et payé de la période, par bon d'engagement : {@code [numéro du bon, liquidé, payé]}. */
    @Query("select e.referencePiece, sum(case when m.type = " + LIQUIDATION + " then m.montant else 0L end),"
            + " sum(case when m.type = " + PAIEMENT + " then m.montant else 0L end)"
            + " from MouvementBudgetaireEntity m join OperationBudgetaireEntity o on o.id = m.operationId"
            + " join OperationBudgetaireEntity e on e.id = m.operationOrigineId"
            + " where m.type in (" + LIQUIDATION + ", " + PAIEMENT + ") and o.dateOperation between :debut and :fin"
            + " group by e.referencePiece order by e.referencePiece")
    List<Object[]> liquideEtPayeParEngagement(@Param("debut") LocalDate debut, @Param("fin") LocalDate fin);

    /** Liquidations de la période : {@code [numéro, montant, date, écriture qui la constate]}. */
    @Query("select o.referencePiece, sum(m.montant), max(o.dateOperation), li.ecritureId from MouvementBudgetaireEntity m"
            + " join OperationBudgetaireEntity o on o.id = m.operationId"
            + " left join LiquidationEntity li on li.numero = o.referencePiece"
            + " where m.type = " + LIQUIDATION + " and o.dateOperation between :debut and :fin"
            + " group by o.referencePiece, li.ecritureId order by o.referencePiece")
    List<Object[]> liquidationsDuMois(@Param("debut") LocalDate debut, @Param("fin") LocalDate fin);

    /**
     * Mouvements d'un exercice jusqu'à {@code fin}, totalisés par ligne et par
     * type : {@code [ligne, type, total depuis début, total]}.
     */
    @Query("select m.ligneId, m.type, sum(case when o.dateOperation >= :debut then m.montant else 0L end),"
            + " sum(m.montant) from MouvementBudgetaireEntity m join OperationBudgetaireEntity o on o.id = m.operationId"
            + " where o.exerciceId = :exercice and o.dateOperation <= :fin group by m.ligneId, m.type")
    List<Object[]> compteursAuJour(@Param("exercice") UUID exerciceId, @Param("debut") LocalDate debut,
                                   @Param("fin") LocalDate fin);

    interface SoldeLigne {
        UUID getLigneId();

        Long getSolde();
    }
}
