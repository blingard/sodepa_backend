package com.sodepa.erp.budgetaire.projet.infrastructure.repo;

import com.sodepa.erp.budgetaire.projet.application.TypeAnnexe;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.AnnexeEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/** Accès aux plans annexés. */
public interface AnnexeRepository extends JpaRepository<AnnexeEntity, UUID> {

    Optional<AnnexeEntity> findByProjetIdAndType(UUID projetId, TypeAnnexe type);
}
