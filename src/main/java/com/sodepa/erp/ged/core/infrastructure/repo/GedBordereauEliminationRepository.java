package com.sodepa.erp.ged.core.infrastructure.repo;

import com.sodepa.erp.ged.core.domain.GedEliminationStatus;
import com.sodepa.erp.ged.core.infrastructure.entities.GedBordereauEliminationEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt JPA des bordereaux d'élimination SAE Maker-Checker.
 */
@Repository
public interface GedBordereauEliminationRepository extends JpaRepository<GedBordereauEliminationEntity, UUID> {

    List<GedBordereauEliminationEntity> findByTenantIdOrderByCreeLeDesc(String tenantId);

    Optional<GedBordereauEliminationEntity> findByTenantIdAndId(String tenantId, UUID id);

    long countByTenantId(String tenantId);

    boolean existsByTenantIdAndNumeroBordereauIgnoreCase(String tenantId, String numeroBordereau);

    List<GedBordereauEliminationEntity> findByTenantIdAndStatutOrderByCreeLeDesc(
            String tenantId,
            GedEliminationStatus statut
    );
}
