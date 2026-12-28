package com.sodepa.erp.budgetaire.transitoire.infrastructure.repo;

import com.sodepa.erp.budgetaire.transitoire.infrastructure.entities.RegimeTransitoireEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface RegimeTransitoireRepository extends JpaRepository<RegimeTransitoireEntity, UUID> {

    Optional<RegimeTransitoireEntity> findByExerciceId(UUID exerciceId);
}
