package com.sodepa.erp.budgetaire.ecart.infrastructure.repo;

import com.sodepa.erp.budgetaire.ecart.infrastructure.entities.ExplicationEcartEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Accès aux explications d'écarts. */
public interface ExplicationEcartRepository extends JpaRepository<ExplicationEcartEntity, UUID> {

    List<ExplicationEcartEntity> findByMoisAndLigneIdIn(Integer mois, Collection<UUID> ligneIds);

    Optional<ExplicationEcartEntity> findByLigneIdAndMois(UUID ligneId, Integer mois);
}
