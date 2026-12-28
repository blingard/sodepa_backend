package com.sodepa.erp.budgetaire.importation.infrastructure.repo;

import com.sodepa.erp.budgetaire.importation.infrastructure.entities.EtatVersionBudget;
import com.sodepa.erp.budgetaire.importation.infrastructure.entities.VersionBudgetEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

/** Accès aux versions importées du budget. */
public interface VersionBudgetRepository extends JpaRepository<VersionBudgetEntity, UUID> {

    Page<VersionBudgetEntity> findByExerciceId(UUID exerciceId, Pageable pageable);

    Optional<VersionBudgetEntity> findByExerciceIdAndEtat(UUID exerciceId, EtatVersionBudget etat);

    @Query("select coalesce(max(v.numero), 0) from VersionBudgetEntity v where v.exerciceId = :exerciceId")
    int dernierNumero(@Param("exerciceId") UUID exerciceId);
}
