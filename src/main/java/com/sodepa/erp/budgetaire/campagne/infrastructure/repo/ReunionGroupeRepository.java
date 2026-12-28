package com.sodepa.erp.budgetaire.campagne.infrastructure.repo;

import com.sodepa.erp.budgetaire.campagne.infrastructure.entities.ReunionGroupeEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/** Accès aux réunions du groupe de travail. */
public interface ReunionGroupeRepository extends JpaRepository<ReunionGroupeEntity, UUID> {

    List<ReunionGroupeEntity> findByGroupeIdOrderByPrevueLe(UUID groupeId);
}
