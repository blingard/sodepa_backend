package com.sodepa.erp.budgetaire.execution.infrastructure.repo;

import com.sodepa.erp.budgetaire.execution.infrastructure.entities.OperationBudgetaireEntity;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeOperation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface OperationBudgetaireRepository extends JpaRepository<OperationBudgetaireEntity, UUID> {

    Optional<OperationBudgetaireEntity> findByCleIdempotence(String cleIdempotence);

    /** Une correction existe-t-elle déjà pour cette opération ? */
    boolean existsByTypeAndOperationOrigineId(TypeOperation type, UUID operationOrigineId);
}
