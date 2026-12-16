package com.sodepa.erp.ged.core.infrastructure.repo;

import com.sodepa.erp.ged.core.infrastructure.entities.GedVerrouEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt JPA des verrous exclusifs Check-Out / Check-In Collabora sur les documents GED.
 */
@Repository
public interface GedVerrouRepository extends JpaRepository<GedVerrouEntity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from GedVerrouEntity v where v.documentId = :documentId")
    Optional<GedVerrouEntity> findForUpdate(@Param("documentId") UUID documentId);

    Optional<GedVerrouEntity> findByDocumentId(UUID documentId);

    long deleteByExpireLeBefore(Instant cutoff);
}
