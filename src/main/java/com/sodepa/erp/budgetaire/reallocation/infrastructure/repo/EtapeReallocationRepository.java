package com.sodepa.erp.budgetaire.reallocation.infrastructure.repo;

import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.EtapeReallocationEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/** Historique des demandes de réallocation. */
public interface EtapeReallocationRepository extends JpaRepository<EtapeReallocationEntity, UUID> {

    List<EtapeReallocationEntity> findByReallocationIdOrderByRang(UUID reallocationId);

    int countByReallocationId(UUID reallocationId);
}
