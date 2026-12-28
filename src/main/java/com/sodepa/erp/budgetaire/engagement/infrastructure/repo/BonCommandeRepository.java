package com.sodepa.erp.budgetaire.engagement.infrastructure.repo;

import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.BonCommandeEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatBonCommande;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BonCommandeRepository extends JpaRepository<BonCommandeEntity, UUID> {

    Optional<BonCommandeEntity> findByEngagementId(UUID engagementId);

    List<BonCommandeEntity> findByEngagementIdIn(Collection<UUID> engagementIds);

    @Query("select b from BonCommandeEntity b, EngagementEntity e where e.id = b.engagementId and b.etat in :etats"
            + " and (:toutes = true or e.structureId in :structures)")
    Page<BonCommandeEntity> rechercher(@Param("etats") Collection<EtatBonCommande> etats, @Param("toutes") boolean toutes,
                                       @Param("structures") Collection<UUID> structures, Pageable pageable);
}
