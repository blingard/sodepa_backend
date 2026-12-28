package com.sodepa.erp.budgetaire.paiement.infrastructure.repo;

import com.sodepa.erp.budgetaire.paiement.infrastructure.entities.PaiementEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaiementRepository extends JpaRepository<PaiementEntity, UUID> {

    Optional<PaiementEntity> findByCle(String cle);

    List<PaiementEntity> findByEngagementIdOrderByDatePaiementAscConstateLeAsc(UUID engagementId);
}
