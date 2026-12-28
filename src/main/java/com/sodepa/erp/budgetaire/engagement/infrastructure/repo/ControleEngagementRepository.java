package com.sodepa.erp.budgetaire.engagement.infrastructure.repo;

import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.ControleEngagementEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ControleEngagementRepository extends JpaRepository<ControleEngagementEntity, UUID> {

    List<ControleEngagementEntity> findByEngagementIdOrderByRang(UUID engagementId);
}
