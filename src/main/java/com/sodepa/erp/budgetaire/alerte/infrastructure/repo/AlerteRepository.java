package com.sodepa.erp.budgetaire.alerte.infrastructure.repo;

import com.sodepa.erp.budgetaire.alerte.infrastructure.entities.AlerteEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface AlerteRepository extends JpaRepository<AlerteEntity, UUID> {

    boolean existsByLigneIdAndSeuil(UUID ligneId, Integer seuil);
}
