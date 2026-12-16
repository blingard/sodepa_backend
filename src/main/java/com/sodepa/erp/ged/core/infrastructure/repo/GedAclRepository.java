package com.sodepa.erp.ged.core.infrastructure.repo;

import com.sodepa.erp.ged.core.domain.GedAclTargetType;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAclEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Dépôt JPA des règles ACL granulaires sur dossiers et documents GED.
 */
@Repository
public interface GedAclRepository extends JpaRepository<GedAclEntity, UUID> {

    List<GedAclEntity> findByCibleTypeAndCibleId(GedAclTargetType cibleType, UUID cibleId);

    List<GedAclEntity> findByCibleTypeAndCibleIdIn(GedAclTargetType cibleType, Collection<UUID> cibleIds);
}
