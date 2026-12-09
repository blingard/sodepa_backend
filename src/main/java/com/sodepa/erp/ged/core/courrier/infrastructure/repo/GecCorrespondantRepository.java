package com.sodepa.erp.ged.core.courrier.infrastructure.repo;

import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecCorrespondantEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt JPA de l'annuaire des correspondants GEC (personnes physiques et morales externes/internes).
 */
@Repository
public interface GecCorrespondantRepository extends JpaRepository<GecCorrespondantEntity, UUID> {

    List<GecCorrespondantEntity> findByTenantIdOrderByRaisonSocialeAsc(String tenantId);

    List<GecCorrespondantEntity> findByTenantIdAndActifTrueOrderByRaisonSocialeAsc(String tenantId);

    Optional<GecCorrespondantEntity> findByTenantIdAndId(String tenantId, UUID id);

    boolean existsByTenantIdAndRaisonSocialeIgnoreCase(String tenantId, String raisonSociale);
}
