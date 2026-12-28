package com.sodepa.erp.budgetaire.engagement.infrastructure.repo;

import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.RepriseEngagementEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RepriseEngagementRepository extends JpaRepository<RepriseEngagementEntity, UUID> {

    List<RepriseEngagementEntity> findByEngagementIdOrderByAnnee(UUID engagementId);

    /** Parts de marchés à engager cette année-là et pas encore reprises. */
    List<RepriseEngagementEntity> findByAnneeAndReprisParIdIsNull(Integer annee);
}
