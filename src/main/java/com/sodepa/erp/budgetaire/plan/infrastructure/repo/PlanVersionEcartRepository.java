package com.sodepa.erp.budgetaire.plan.infrastructure.repo;

import com.sodepa.erp.budgetaire.plan.application.controle.TypeEcart;
import com.sodepa.erp.budgetaire.plan.infrastructure.entities.PlanVersionEcartEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/** Accès aux écarts conservés avec chaque version du plan. */
public interface PlanVersionEcartRepository extends JpaRepository<PlanVersionEcartEntity, UUID> {

    List<PlanVersionEcartEntity> findByVersionIdOrderByRangAsc(UUID versionId);

    Page<PlanVersionEcartEntity> findByVersionId(UUID versionId, Pageable pageable);

    Page<PlanVersionEcartEntity> findByVersionIdAndType(UUID versionId, TypeEcart type, Pageable pageable);
}
