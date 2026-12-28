package com.sodepa.erp.budgetaire.projet.infrastructure.repo;

import com.sodepa.erp.budgetaire.projet.infrastructure.entities.PropositionLigneEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Accès aux lignes proposées. */
public interface PropositionLigneRepository extends JpaRepository<PropositionLigneEntity, UUID> {

    List<PropositionLigneEntity> findByPropositionIdIn(Collection<UUID> propositionIds);
}
