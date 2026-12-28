package com.sodepa.erp.budgetaire.exercice.infrastructure.repo;

import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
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

    /** Retient l'exercice pendant une opération : elles passent ensemble, la clôture les attend. */
    @Query(value = "SELECT CAST(id AS varchar) FROM budget_exercice WHERE id = :id FOR SHARE", nativeQuery = true)
    String partager(@Param("id") UUID id);

    /** L'exercice, verrouillé : fait passer l'un après l'autre deux engagements de la même paie. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from ExerciceBudgetaireEntity e where e.id = :id")
    Optional<ExerciceBudgetaireEntity> verrouiller(@Param("id") UUID id);

    /** Même verrou par l'année : la clôture lit l'exercice une fois les opérations en cours finies. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from ExerciceBudgetaireEntity e where e.annee = :annee")
    Optional<ExerciceBudgetaireEntity> verrouillerAnnee(@Param("annee") Integer annee);
}
