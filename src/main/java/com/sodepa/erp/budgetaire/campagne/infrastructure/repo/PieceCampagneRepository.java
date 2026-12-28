package com.sodepa.erp.budgetaire.campagne.infrastructure.repo;

import com.sodepa.erp.budgetaire.campagne.infrastructure.entities.PieceCampagneEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Accès aux pièces de la campagne. */
public interface PieceCampagneRepository extends JpaRepository<PieceCampagneEntity, UUID> {

    List<PieceCampagneEntity> findByObjetIdInOrderByDeposeeLe(Collection<UUID> objetIds);
}
