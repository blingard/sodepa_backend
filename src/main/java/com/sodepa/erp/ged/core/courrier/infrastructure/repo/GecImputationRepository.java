package com.sodepa.erp.ged.core.courrier.infrastructure.repo;

import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecImputationEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt JPA des imputations et sous-imputations arborescentes sur courriers GEC.
 */
@Repository
public interface GecImputationRepository extends JpaRepository<GecImputationEntity, UUID> {

    @Query("""
            SELECT i FROM GecImputationEntity i
            JOIN FETCH i.courrier c
            JOIN FETCH c.document d
            WHERE i.id = :id AND d.tenantId = :tenantId
            """)
    Optional<GecImputationEntity> findByIdAndTenantId(
            @Param("id") UUID id,
            @Param("tenantId") String tenantId
    );

    @Query("""
            SELECT i FROM GecImputationEntity i
            JOIN FETCH i.courrier c
            JOIN FETCH c.document d
            LEFT JOIN FETCH i.parentImputation p
            WHERE c.id = :courrierId AND d.tenantId = :tenantId
            ORDER BY i.creeLe ASC
            """)
    List<GecImputationEntity> findByCourrierIdAndTenantIdOrderByCreeLeAsc(
            @Param("courrierId") UUID courrierId,
            @Param("tenantId") String tenantId
    );

    @Query("""
            SELECT i FROM GecImputationEntity i
            JOIN FETCH i.courrier c
            JOIN FETCH c.document d
            LEFT JOIN FETCH i.parentImputation p
            WHERE c.id IN :courrierIds AND d.tenantId = :tenantId
            ORDER BY i.creeLe ASC
            """)
    List<GecImputationEntity> findByCourrierIdInAndTenantIdOrderByCreeLeAsc(
            @Param("courrierIds") Collection<UUID> courrierIds,
            @Param("tenantId") String tenantId
    );

    @Query("""
            SELECT i FROM GecImputationEntity i
            JOIN FETCH i.courrier c
            JOIN FETCH c.document d
            WHERE c.id = :courrierId AND i.statut IN :statuses
            ORDER BY i.creeLe ASC
            """)
    List<GecImputationEntity> findByCourrierIdAndStatutIn(
            @Param("courrierId") UUID courrierId,
            @Param("statuses") Collection<String> statuses
    );
}
