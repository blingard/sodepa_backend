package com.sodepa.erp.budgetaire.engagement.infrastructure.repo;

import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.SignatureEngagementEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SignatureEngagementRepository extends JpaRepository<SignatureEngagementEntity, UUID> {

    List<SignatureEngagementEntity> findByEngagementId(UUID engagementId);
}
