package com.sodepa.erp.budgetaire.reallocation.infrastructure.repo;

import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.SaisineTutelleEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/** Saisines des tutelles. */
public interface SaisineTutelleRepository extends JpaRepository<SaisineTutelleEntity, UUID> {

    List<SaisineTutelleEntity> findByReallocationIdOrderBySaisieLe(UUID reallocationId);

    boolean existsByReallocationIdAndRepondueLeIsNull(UUID reallocationId);
}
