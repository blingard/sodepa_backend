package com.sodepa.erp.ged.core.infrastructure.repo;

import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt JPA des documents logiques GED.
 */
@Repository
public interface GedDocumentRepository extends JpaRepository<GedDocumentEntity, UUID> {

    Optional<GedDocumentEntity> findByTenantIdAndId(String tenantId, UUID id);

    Optional<GedDocumentEntity> findByTenantIdAndNumeroChrono(String tenantId, String numeroChrono);

    Optional<GedDocumentEntity> findByPublicSlug(String publicSlug);

    boolean existsByPublicSlug(String publicSlug);

    List<GedDocumentEntity> findByTenantIdAndDossierIdOrderByCreeLeDesc(String tenantId, UUID dossierId);

    List<GedDocumentEntity> findByTenantIdOrderByCreeLeDesc(String tenantId, Pageable pageable);

    List<GedDocumentEntity> findByTenantIdAndStatutCycleVieOrderByModifieLeDesc(
            String tenantId,
            DocumentLifecycleStatus statutCycleVie,
            Pageable pageable
    );

    long countByTypeDocumentId(UUID typeDocumentId);

    List<GedDocumentEntity> findByTenantIdAndDossierIdIn(String tenantId, java.util.Collection<UUID> dossierIds);

    List<GedDocumentEntity> findByTenantId(String tenantId);

    List<GedDocumentEntity> findByLegalHoldFalseAndStatutCycleVieInAndDateFinDuaLessThanEqual(
            java.util.Collection<DocumentLifecycleStatus> statuts,
            java.time.LocalDate referenceDate
    );
}
