package com.sodepa.erp.ged.core.infrastructure.repo;

import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentLienEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

/**
 * Dépôt JPA des liens transverses entre documents GED et entités métier.
 */
@Repository
public interface GedDocumentLienRepository extends JpaRepository<GedDocumentLienEntity, UUID> {

    List<GedDocumentLienEntity> findByDocumentIdOrderByCreeLeDesc(UUID documentId);

    List<GedDocumentLienEntity> findByTypeCibleAndCibleId(String typeCible, String cibleId);

    boolean existsByDocumentIdAndTypeCibleAndCibleIdAndRoleLien(
            UUID documentId,
            String typeCible,
            String cibleId,
            String roleLien
    );
}
