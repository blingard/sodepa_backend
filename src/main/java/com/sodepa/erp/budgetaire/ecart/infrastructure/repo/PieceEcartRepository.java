package com.sodepa.erp.budgetaire.ecart.infrastructure.repo;

import com.sodepa.erp.budgetaire.ecart.infrastructure.entities.PieceEcartEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Accès aux justificatifs des écarts. */
public interface PieceEcartRepository extends JpaRepository<PieceEcartEntity, UUID> {

    List<PieceEcartEntity> findByExplicationIdInOrderByDeposeLe(Collection<UUID> explicationIds);
}
