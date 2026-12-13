package com.sodepa.erp.budgetaire.plan.infrastructure.repo;

import com.sodepa.erp.budgetaire.plan.infrastructure.entities.EtatPlanVersion;
import com.sodepa.erp.budgetaire.plan.infrastructure.entities.PlanVersionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Accès aux versions du plan de codification. */
public interface PlanVersionRepository extends JpaRepository<PlanVersionEntity, UUID> {

    List<PlanVersionEntity> findByEtat(EtatPlanVersion etat);

    /** Dernière version de cet état, par date d'effet : la plus récente validée, par exemple. */
    Optional<PlanVersionEntity> findFirstByEtatOrderByDateEffetDesc(EtatPlanVersion etat);
}
