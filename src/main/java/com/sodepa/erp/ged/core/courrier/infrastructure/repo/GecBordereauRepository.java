package com.sodepa.erp.ged.core.courrier.infrastructure.repo;

import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecBordereauEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt JPA des bordereaux de transmission PDF générés par la GEC.
 */
@Repository
public interface GecBordereauRepository extends JpaRepository<GecBordereauEntity, UUID> {

    @Query("""
            SELECT b FROM GecBordereauEntity b
            WHERE EXISTS (
                SELECT 1 FROM GedDocumentEntity d
                WHERE d.id = b.documentPdfId AND d.tenantId = :tenantId
            )
            ORDER BY b.genereLe DESC
            """)
    List<GecBordereauEntity> findAllByTenantIdOrderByGenereLeDesc(@Param("tenantId") String tenantId);

    @Query("""
            SELECT b FROM GecBordereauEntity b
            WHERE b.id = :id
              AND EXISTS (
                SELECT 1 FROM GedDocumentEntity d
                WHERE d.id = b.documentPdfId AND d.tenantId = :tenantId
              )
            """)
    Optional<GecBordereauEntity> findByIdAndTenantId(
            @Param("id") UUID id,
            @Param("tenantId") String tenantId
    );

    boolean existsByNumeroBordereauIgnoreCase(String numeroBordereau);
}
