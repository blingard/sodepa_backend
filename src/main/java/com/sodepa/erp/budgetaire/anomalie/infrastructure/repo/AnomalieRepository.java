package com.sodepa.erp.budgetaire.anomalie.infrastructure.repo;

import com.sodepa.erp.budgetaire.anomalie.infrastructure.entities.AnomalieEntity;
import com.sodepa.erp.budgetaire.anomalie.infrastructure.entities.EtatAnomalie;
import com.sodepa.erp.budgetaire.anomalie.infrastructure.entities.TypeAnomalie;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AnomalieRepository extends JpaRepository<AnomalieEntity, UUID> {

    Optional<AnomalieEntity> findFirstByTypeAndReferenceAndEtat(TypeAnomalie type, String reference, EtatAnomalie etat);

    Page<AnomalieEntity> findByEtat(EtatAnomalie etat, Pageable pageable);
}
