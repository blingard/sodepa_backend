package com.sodepa.erp.budgetaire.campagne.infrastructure.repo;

import com.sodepa.erp.budgetaire.campagne.infrastructure.entities.EtapeCampagneEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Accès aux étapes des campagnes. */
public interface EtapeCampagneRepository extends JpaRepository<EtapeCampagneEntity, UUID> {

    List<EtapeCampagneEntity> findByCampagneIdOrderByNumero(UUID campagneId);

    @Query("select e from EtapeCampagneEntity e join CampagneEntity c on c.id = e.campagneId"
            + " where c.exerciceId = :exerciceId and e.numero = :numero")
    Optional<EtapeCampagneEntity> trouver(@Param("exerciceId") UUID exerciceId, @Param("numero") int numero);
}
