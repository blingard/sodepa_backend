package com.sodepa.erp.budgetaire.plan.infrastructure.repo;

import com.sodepa.erp.budgetaire.plan.infrastructure.entities.PlanVersionElementEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/** Accès à l'instantané des versions du plan. */
public interface PlanVersionElementRepository extends JpaRepository<PlanVersionElementEntity, UUID> {

    /** Instantané d'une version, dans l'ordre du fichier importé. */
    List<PlanVersionElementEntity> findByVersionIdOrderByLigneFichierAsc(UUID versionId);
}
