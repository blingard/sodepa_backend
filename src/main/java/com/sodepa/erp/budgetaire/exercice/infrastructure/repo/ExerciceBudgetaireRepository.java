package com.sodepa.erp.budgetaire.exercice.infrastructure.repo;

import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Accès aux exercices budgétaires. */
public interface ExerciceBudgetaireRepository extends JpaRepository<ExerciceBudgetaireEntity, UUID> {

    boolean existsByAnnee(Integer annee);

    Optional<ExerciceBudgetaireEntity> findByAnnee(Integer annee);

    /** Exercice de cette année, l'année écrite comme dans la clé de doublon : [id, libellé]. */
    @Query(value = "SELECT CAST(id AS varchar), 'Exercice ' || annee FROM budget_exercice"
            + " WHERE CAST(annee AS varchar) = :cle", nativeQuery = true)
    List<Object[]> memeAnnee(@Param("cle") String cle);
}
