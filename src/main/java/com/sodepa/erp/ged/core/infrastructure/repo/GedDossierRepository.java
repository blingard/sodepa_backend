package com.sodepa.erp.ged.core.infrastructure.repo;

import com.sodepa.erp.ged.core.infrastructure.entities.GedDossierEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt JPA du plan de classement hiérarchique GED.
 */
@Repository
public interface GedDossierRepository extends JpaRepository<GedDossierEntity, UUID> {

    Optional<GedDossierEntity> findByTenantIdAndCodeIgnoreCase(String tenantId, String code);

    Optional<GedDossierEntity> findByTenantIdAndId(String tenantId, UUID id);

    boolean existsByTenantIdAndCodeIgnoreCase(String tenantId, String code);

    List<GedDossierEntity> findByTenantIdOrderByMaterializedPathAsc(String tenantId);

    List<GedDossierEntity> findByTenantIdAndParentIdOrderByNomAsc(String tenantId, UUID parentId);

    List<GedDossierEntity> findByTenantIdAndMaterializedPathStartingWithOrderByMaterializedPathAsc(
            String tenantId,
            String pathPrefix
    );
}
