package com.sodepa.erp.budgetaire.programmation.infrastructure.repo;

import com.sodepa.erp.budgetaire.programmation.infrastructure.entities.EvaluationEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/** Accès aux rapports d'évaluation. */
public interface EvaluationRepository extends JpaRepository<EvaluationEntity, UUID> {

    Optional<EvaluationEntity> findByExerciceId(UUID exerciceId);
}
