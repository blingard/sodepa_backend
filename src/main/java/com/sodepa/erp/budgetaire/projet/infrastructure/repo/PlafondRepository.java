package com.sodepa.erp.budgetaire.projet.infrastructure.repo;

import com.sodepa.erp.budgetaire.projet.infrastructure.entities.PlafondEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/** Accès aux plafonds des débats. */
public interface PlafondRepository extends JpaRepository<PlafondEntity, UUID> {

    List<PlafondEntity> findByExerciceId(UUID exerciceId);
}
