package com.sodepa.erp.budgetaire.reallocation.infrastructure.repo;

import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.VersionRectifieeEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Versions rectifiées des exercices. */
public interface VersionRectifieeRepository extends JpaRepository<VersionRectifieeEntity, UUID> {

    List<VersionRectifieeEntity> findByExerciceIdOrderByRangDesc(UUID exerciceId);

    /** Numéro au journal de la dernière opération de cette version ; vide si elle n'existe pas. */
    @Query("select o.numero from VersionRectifieeEntity v join OperationBudgetaireEntity o on o.id = v.operationId"
            + " where v.exerciceId = :exerciceId and v.rang = :rang")
    Optional<Long> numeroDeLaDerniereOperation(@Param("exerciceId") UUID exerciceId, @Param("rang") int rang);

    Optional<VersionRectifieeEntity> findByReallocationId(UUID reallocationId);

    /** Rang de la dernière version ; 0 si le budget n'a jamais été rectifié. */
    @Query("select coalesce(max(v.rang), 0) from VersionRectifieeEntity v where v.exerciceId = :exerciceId")
    int dernierRang(@Param("exerciceId") UUID exerciceId);

    /**
     * Crédit de chaque ligne après l'opération de ce numéro : le crédit voté,
     * plus les réallocations du journal jusqu'à elle. Rangs {@code [ligne, code
     * élément, libellé élément, code nature, libellé nature, structure, crédit
     * initial, crédit]}.
     */
    @Query(value = "select l.id, e.code, e.libelle, n.code, n.libelle, l.structureId, l.creditInitial,"
            + " l.creditInitial + (select coalesce(sum(m.montant), 0L) from MouvementBudgetaireEntity m"
            + " join OperationBudgetaireEntity o on o.id = m.operationId where m.ligneId = l.id"
            + " and m.type = com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeMouvement.REALLOCATION"
            + " and o.numero <= :numero)"
            + " from LigneBudgetaireEntity l"
            + " join ElementProgrammatiqueEntity e on e.id = l.elementId"
            + " join NatureBudgetaireEntity n on n.id = l.natureId"
            + " where l.exerciceId = :exerciceId and (:toutes = true or l.structureId in :structures)"
            + " and (:modifiees = false or exists (select 1 from MouvementBudgetaireEntity m"
            + " join OperationBudgetaireEntity o on o.id = m.operationId where m.ligneId = l.id"
            + " and m.type = com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeMouvement.REALLOCATION"
            + " and o.numero <= :numero))"
            + " order by e.code, n.code, l.id",
            countQuery = "select count(l) from LigneBudgetaireEntity l"
                    + " where l.exerciceId = :exerciceId and (:toutes = true or l.structureId in :structures)"
                    + " and (:modifiees = false or exists (select 1 from MouvementBudgetaireEntity m"
                    + " join OperationBudgetaireEntity o on o.id = m.operationId where m.ligneId = l.id"
                    + " and m.type = com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeMouvement.REALLOCATION"
                    + " and o.numero <= :numero))")
    Page<Object[]> credits(@Param("exerciceId") UUID exerciceId, @Param("numero") long numero,
                           @Param("modifiees") boolean modifiees, @Param("toutes") boolean toutes,
                           @Param("structures") Collection<UUID> structures, Pageable pageable);
}
