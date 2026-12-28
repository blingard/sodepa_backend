package com.sodepa.erp.budgetaire.indicateur.infrastructure.repo;

import com.sodepa.erp.budgetaire.indicateur.infrastructure.entities.ValeurIndicateurEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Accès aux valeurs atteintes des indicateurs. */
public interface ValeurIndicateurRepository extends JpaRepository<ValeurIndicateurEntity, UUID> {

    List<ValeurIndicateurEntity> findByExerciceIdAndTrimestre(UUID exerciceId, Integer trimestre);

    Optional<ValeurIndicateurEntity> findByElementIdAndIndicateurAndExerciceIdAndTrimestre(
            UUID elementId, String indicateur, UUID exerciceId, Integer trimestre);

    /** Indicateurs des éléments actifs, dans l'ordre du plan : {@code [élément, IndicateurElement]}. */
    @Query("select e.id, i from ElementProgrammatiqueEntity e join e.indicateurs i where e.actif = true"
            + " order by e.code, index(i)")
    List<Object[]> indicateurs();
}
