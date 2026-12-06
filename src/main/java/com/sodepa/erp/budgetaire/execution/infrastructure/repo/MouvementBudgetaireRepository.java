package com.sodepa.erp.budgetaire.execution.infrastructure.repo;

import com.sodepa.erp.budgetaire.execution.infrastructure.entities.MouvementBudgetaireEntity;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeMouvement;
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

    interface SoldeLigne {
        UUID getLigneId();

        Long getSolde();
    }
}
