package com.sodepa.erp.budgetaire.programmation.infrastructure.repo;

import com.sodepa.erp.budgetaire.programmation.infrastructure.entities.PerformanceEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Accès aux projets de performance. */
public interface PerformanceRepository extends JpaRepository<PerformanceEntity, UUID> {

    Optional<PerformanceEntity> findByExerciceIdAndProgrammeId(UUID exerciceId, UUID programmeId);

    List<PerformanceEntity> findByExerciceId(UUID exerciceId);
}
