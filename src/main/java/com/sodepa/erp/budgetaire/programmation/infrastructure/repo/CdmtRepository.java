package com.sodepa.erp.budgetaire.programmation.infrastructure.repo;

import com.sodepa.erp.budgetaire.programmation.infrastructure.entities.CdmtEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Accès aux CDMT. */
public interface CdmtRepository extends JpaRepository<CdmtEntity, UUID> {

    Optional<CdmtEntity> findByExerciceIdAndProgrammeId(UUID exerciceId, UUID programmeId);

    List<CdmtEntity> findByExerciceId(UUID exerciceId);
}
