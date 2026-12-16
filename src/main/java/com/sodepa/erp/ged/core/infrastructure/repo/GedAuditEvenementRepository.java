package com.sodepa.erp.ged.core.infrastructure.repo;

import com.sodepa.erp.ged.core.infrastructure.entities.GedAuditEvenementEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt JPA du journal d'audit probant PostgreSQL (chaînage SHA-256).
 */
@Repository
public interface GedAuditEvenementRepository extends JpaRepository<GedAuditEvenementEntity, UUID> {

    Optional<GedAuditEvenementEntity> findTopByOrderByHorodatageDescIdDesc();

    List<GedAuditEvenementEntity> findByTenantIdOrderByHorodatageDesc(String tenantId, Pageable pageable);

    List<GedAuditEvenementEntity> findByTenantIdAndDocumentIdOrderByHorodatageDesc(
            String tenantId,
            UUID documentId,
            Pageable pageable
    );

    List<GedAuditEvenementEntity> findByOrderByHorodatageDesc(Pageable pageable);
}
