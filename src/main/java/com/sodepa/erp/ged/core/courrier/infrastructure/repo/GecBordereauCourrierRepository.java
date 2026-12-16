package com.sodepa.erp.ged.core.courrier.infrastructure.repo;

import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecBordereauCourrierEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Dépôt JPA de l'association bordereau ↔ courriers transmis.
 */
@Repository
public interface GecBordereauCourrierRepository extends JpaRepository<GecBordereauCourrierEntity, UUID> {

    @Query("""
            SELECT bc FROM GecBordereauCourrierEntity bc
            JOIN FETCH bc.courrier c
            JOIN FETCH c.document d
            LEFT JOIN FETCH c.correspondant
            WHERE bc.bordereau.id IN :bordereauIds AND d.tenantId = :tenantId
            ORDER BY c.numeroRegistre ASC
            """)
    List<GecBordereauCourrierEntity> findByBordereauIdInAndTenantId(
            @Param("bordereauIds") Collection<UUID> bordereauIds,
            @Param("tenantId") String tenantId
    );

    @Query("""
            SELECT bc FROM GecBordereauCourrierEntity bc
            JOIN FETCH bc.courrier c
            JOIN FETCH c.document d
            LEFT JOIN FETCH c.correspondant
            WHERE bc.bordereau.id = :bordereauId AND d.tenantId = :tenantId
            ORDER BY c.numeroRegistre ASC
            """)
    List<GecBordereauCourrierEntity> findByBordereauIdAndTenantId(
            @Param("bordereauId") UUID bordereauId,
            @Param("tenantId") String tenantId
    );

    boolean existsByBordereauIdAndCourrierId(UUID bordereauId, UUID courrierId);
}
