package com.sodepa.erp.budgetaire.execution.infrastructure.repo;

import com.sodepa.erp.budgetaire.execution.infrastructure.entities.MouvementBudgetaireEntity;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeMouvement;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface MouvementBudgetaireRepository extends JpaRepository<MouvementBudgetaireEntity, UUID> {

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

    interface SoldeLigne {
        UUID getLigneId();

        Long getSolde();
    }
}
