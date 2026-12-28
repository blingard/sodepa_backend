package com.sodepa.erp.budgetaire.engagement.infrastructure.repo;

import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.PieceEngagementEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface PieceEngagementRepository extends JpaRepository<PieceEngagementEntity, UUID> {

    List<PieceEngagementEntity> findByEngagementIdOrderByDeposeLe(UUID engagementId);

    List<PieceEngagementEntity> findByLiquidationIdIn(Collection<UUID> liquidationIds);
}
