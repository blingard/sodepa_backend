package com.sodepa.erp.ged.core.infrastructure.repo;

import com.sodepa.erp.ged.core.infrastructure.entities.GedChronoCompteurEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt JPA des compteurs chronologiques avec verrouillage pessimiste en base.
 */
@Repository
public interface GedChronoCompteurRepository extends JpaRepository<GedChronoCompteurEntity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT c FROM GedChronoCompteurEntity c
            WHERE c.tenantId = :tenantId
              AND c.typeDocument.id = :typeDocumentId
              AND c.annee = :annee
              AND c.uniteCode = :uniteCode
            """)
    Optional<GedChronoCompteurEntity> findForUpdate(
            @Param("tenantId") String tenantId,
            @Param("typeDocumentId") UUID typeDocumentId,
            @Param("annee") int annee,
            @Param("uniteCode") String uniteCode
    );
}
