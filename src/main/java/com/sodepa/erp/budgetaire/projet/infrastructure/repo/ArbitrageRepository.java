package com.sodepa.erp.budgetaire.projet.infrastructure.repo;

import com.sodepa.erp.budgetaire.projet.infrastructure.entities.ArbitrageEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/** Accès aux arbitrages. */
public interface ArbitrageRepository extends JpaRepository<ArbitrageEntity, UUID> {

    List<ArbitrageEntity> findByProjetLigneIdOrderByArbitreLe(UUID projetLigneId);
}
