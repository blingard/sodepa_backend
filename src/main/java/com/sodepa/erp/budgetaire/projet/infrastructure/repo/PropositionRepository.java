package com.sodepa.erp.budgetaire.projet.infrastructure.repo;

import com.sodepa.erp.budgetaire.projet.application.TypeProposition;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.PropositionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Accès aux propositions des programmes et des unités. */
public interface PropositionRepository extends JpaRepository<PropositionEntity, UUID> {

    List<PropositionEntity> findByExerciceId(UUID exerciceId);

    @Query("select p from PropositionEntity p where p.exerciceId = :exerciceId and p.type = :type"
            + " and coalesce(p.programmeId, p.structureId) = :objetId")
    Optional<PropositionEntity> trouver(@Param("exerciceId") UUID exerciceId, @Param("type") TypeProposition type,
                                        @Param("objetId") UUID objetId);
}
