package com.sodepa.erp.tresorerie.regies.infrastructure.repo;

import com.sodepa.erp.tresorerie.regies.infrastructure.entities.StatutApprovisionnementRegie;
import com.sodepa.erp.tresorerie.regies.infrastructure.entities.TresorerieRegieApprovisionnementEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt Spring Data JPA pour l'accès aux données et la persistance de `TresorerieRegieApprovisionnementRepository`.
 */
@Repository
public interface TresorerieRegieApprovisionnementRepository extends JpaRepository<TresorerieRegieApprovisionnementEntity, UUID> {
    Optional<TresorerieRegieApprovisionnementEntity> findByNumeroDemande(String numeroDemande);
    List<TresorerieRegieApprovisionnementEntity> findByRegieIdOrderByDateDemandeDesc(UUID regieId);

    /** Demandes de la régie qui attendent la signature du DAF ou du DG : [id, numéro — montant]. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT CAST(id AS varchar), numero_demande || ' — '"
            + " || CAST(montant_demande_fcfa AS varchar) || ' FCFA' FROM tresorerie_regie_approvisionnements"
            + " WHERE CAST(regie_id AS varchar) = :regie AND statut IN ('EN_ATTENTE_DAF', 'EN_ATTENTE_DG')", nativeQuery = true)
    List<Object[]> enAttenteMemeRegie(@org.springframework.data.repository.query.Param("regie") String regie);
    Page<TresorerieRegieApprovisionnementEntity> findByStatut(StatutApprovisionnementRegie statut, Pageable pageable);
}
