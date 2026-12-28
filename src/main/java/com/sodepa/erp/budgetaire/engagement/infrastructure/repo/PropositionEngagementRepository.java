package com.sodepa.erp.budgetaire.engagement.infrastructure.repo;

import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.PropositionEngagementEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PropositionEngagementRepository extends JpaRepository<PropositionEngagementEntity, UUID> {

    Optional<PropositionEngagementEntity> findByModuleAndDossierId(String module, UUID dossierId);

    /** Propositions sans bon d'engagement en vigueur, les plus anciennes d'abord. */
    @Query("select p from PropositionEngagementEntity p where (p.engagementId is null or exists ("
            + "select e from EngagementEntity e where e.id = p.engagementId and e.etat = EtatEngagement.ANNULE))"
            + " and (:toutes = true or p.structureId in :structures) order by p.proposeLe")
    List<PropositionEngagementEntity> aEngager(@Param("toutes") boolean toutes,
                                               @Param("structures") Collection<UUID> structures);
}
