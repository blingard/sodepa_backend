package com.sodepa.erp.ged.core.infrastructure.repo;

import com.sodepa.erp.ged.core.infrastructure.entities.GedTypeDocumentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt JPA du catalogue paramétrable des types de documents GED.
 */
@Repository
public interface GedTypeDocumentRepository extends JpaRepository<GedTypeDocumentEntity, UUID> {

    Optional<GedTypeDocumentEntity> findByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCase(String code);

    List<GedTypeDocumentEntity> findAllByActifTrueOrderByLibelleAsc();

    List<GedTypeDocumentEntity> findAllByOrderByLibelleAsc();

    /** Types de document rattachés à ce circuit de validation. */
    List<GedTypeDocumentEntity> findAllByWorkflowDefIdOrderByLibelleAsc(UUID workflowDefId);
}
