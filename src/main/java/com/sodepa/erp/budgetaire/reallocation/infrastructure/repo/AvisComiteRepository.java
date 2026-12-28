package com.sodepa.erp.budgetaire.reallocation.infrastructure.repo;

import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.AvisComiteEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

/** Avis du comité de réallocation. */
public interface AvisComiteRepository extends JpaRepository<AvisComiteEntity, UUID> {
}
