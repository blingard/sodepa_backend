package com.sodepa.erp.ged.core.courrier.infrastructure.repo;

import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecCourrierEntity;
import com.sodepa.erp.ged.core.domain.CourrierSens;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt JPA du registre des courriers GEC (Arrivée, Départ, Interne).
 */
@Repository
public interface GecCourrierRepository extends JpaRepository<GecCourrierEntity, UUID> {

    @Query("""
            SELECT c FROM GecCourrierEntity c
            JOIN FETCH c.document d
            LEFT JOIN FETCH c.correspondant
            WHERE c.id = :id AND d.tenantId = :tenantId
            """)
    Optional<GecCourrierEntity> findDetailedByIdAndTenantId(
            @Param("id") UUID id,
            @Param("tenantId") String tenantId
    );

    @Query("""
            SELECT c FROM GecCourrierEntity c
            JOIN FETCH c.document d
            LEFT JOIN FETCH c.correspondant
            WHERE d.id = :documentId AND d.tenantId = :tenantId
            """)
    Optional<GecCourrierEntity> findByDocumentIdAndTenantId(
            @Param("documentId") UUID documentId,
            @Param("tenantId") String tenantId
    );

    @Query("""
            SELECT c FROM GecCourrierEntity c
            JOIN FETCH c.document d
            LEFT JOIN FETCH c.correspondant
            WHERE d.tenantId = :tenantId
            ORDER BY c.dateReceptionEnvoi DESC, d.creeLe DESC
            """)
    List<GecCourrierEntity> findAllByTenantIdOrderByRecent(@Param("tenantId") String tenantId);

    @Query("""
            SELECT c FROM GecCourrierEntity c
            JOIN FETCH c.document d
            LEFT JOIN FETCH c.correspondant
            WHERE d.tenantId = :tenantId AND c.sens = :sens
            ORDER BY c.dateReceptionEnvoi DESC, d.creeLe DESC
            """)
    List<GecCourrierEntity> findAllByTenantIdAndSensOrderByRecent(
            @Param("tenantId") String tenantId,
            @Param("sens") CourrierSens sens
    );

    @Query("""
            SELECT c FROM GecCourrierEntity c
            JOIN FETCH c.document d
            LEFT JOIN FETCH c.correspondant
            WHERE d.tenantId = :tenantId AND c.id IN :ids
            ORDER BY c.numeroRegistre ASC
            """)
    List<GecCourrierEntity> findAllByTenantIdAndIdIn(
            @Param("tenantId") String tenantId,
            @Param("ids") Collection<UUID> ids
    );

    @Query("""
            SELECT c FROM GecCourrierEntity c
            JOIN FETCH c.document d
            LEFT JOIN FETCH c.correspondant
            WHERE c.dateEcheanceSla IS NOT NULL
              AND c.statutTraitement NOT IN :closedStatuses
            """)
    List<GecCourrierEntity> findOpenWithSla(@Param("closedStatuses") Collection<String> closedStatuses);

    boolean existsByNumeroRegistreIgnoreCase(String numeroRegistre);

    Optional<GecCourrierEntity> findByNumeroRegistreIgnoreCase(String numeroRegistre);
}
