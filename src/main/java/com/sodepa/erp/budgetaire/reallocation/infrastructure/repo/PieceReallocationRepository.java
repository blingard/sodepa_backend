package com.sodepa.erp.budgetaire.reallocation.infrastructure.repo;

import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.PieceReallocationEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Pièces des dossiers de réallocation. */
public interface PieceReallocationRepository extends JpaRepository<PieceReallocationEntity, UUID> {

    List<PieceReallocationEntity> findByReallocationIdOrderByDeposeLe(UUID reallocationId);

    Optional<PieceReallocationEntity> findByIdAndReallocationId(UUID id, UUID reallocationId);
}
