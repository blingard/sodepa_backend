package com.sodepa.erp.budgetaire.importation.infrastructure.repo;

import com.sodepa.erp.budgetaire.importation.infrastructure.entities.VersionBudgetLigneEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/** Accès aux lignes d'une version importée du budget. */
public interface VersionBudgetLigneRepository extends JpaRepository<VersionBudgetLigneEntity, UUID> {

    Page<VersionBudgetLigneEntity> findByVersionId(UUID versionId, Pageable pageable);

    List<VersionBudgetLigneEntity> findByVersionIdOrderByLigneFichier(UUID versionId);
}
