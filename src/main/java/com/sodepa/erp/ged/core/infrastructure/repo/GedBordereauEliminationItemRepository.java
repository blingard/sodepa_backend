package com.sodepa.erp.ged.core.infrastructure.repo;

import com.sodepa.erp.ged.core.domain.GedEliminationStatus;
import com.sodepa.erp.ged.core.infrastructure.entities.GedBordereauEliminationItemEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Dépôt JPA des lignes documentaires rattachées à un bordereau d'élimination SAE.
 */
@Repository
public interface GedBordereauEliminationItemRepository extends JpaRepository<GedBordereauEliminationItemEntity, UUID> {

    List<GedBordereauEliminationItemEntity> findByBordereauIdOrderByNumeroChronoAsc(UUID bordereauId);

    @Query("""
            SELECT COUNT(i) > 0
            FROM GedBordereauEliminationItemEntity i
            JOIN GedBordereauEliminationEntity b ON b.id = i.bordereauId
            WHERE i.documentId IN :documentIds AND b.statut = :statut
            """)
    boolean existsAnyDocumentInBordereauWithStatus(
            @Param("documentIds") Collection<UUID> documentIds,
            @Param("statut") GedEliminationStatus statut
    );
}
