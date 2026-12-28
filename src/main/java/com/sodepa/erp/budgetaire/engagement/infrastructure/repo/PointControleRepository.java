package com.sodepa.erp.budgetaire.engagement.infrastructure.repo;

import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.PointControleEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface PointControleRepository extends JpaRepository<PointControleEntity, UUID> {

    List<PointControleEntity> findByTypeDepenseAndActifTrueOrderByOrdre(TypeDepense typeDepense);

    List<PointControleEntity> findAllByOrderByTypeDepenseAscOrdreAsc();

    boolean existsByTypeDepenseAndLibelleIgnoreCase(TypeDepense typeDepense, String libelle);

    @Query("select coalesce(max(p.ordre), 0) from PointControleEntity p where p.typeDepense = :type")
    int dernierOrdre(@Param("type") TypeDepense typeDepense);
}
