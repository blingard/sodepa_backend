package com.sodepa.erp.comptabilite.generale.infrastructure.repo;

import com.sodepa.erp.comptabilite.generale.infrastructure.entities.CompteBancaireEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface CompteBancaireRepository extends JpaRepository<CompteBancaireEntity, UUID> {

    @Query("""
            SELECT c FROM CompteBancaireEntity c
            JOIN FETCH c.banque b
            WHERE b.id = :banqueId
            ORDER BY c.actif DESC, c.numeroCompte ASC
            """)
    List<CompteBancaireEntity> findByBanqueIdOrderByActifDescNumeroCompteAsc(@Param("banqueId") UUID banqueId);

    @Query("""
            SELECT c FROM CompteBancaireEntity c
            JOIN FETCH c.banque b
            WHERE (:uniteCode = '' OR UPPER(c.uniteOrganisationnelleCode) = :uniteCode)
              AND (:actif IS NULL OR c.actif = :actif)
            ORDER BY b.nom ASC, c.numeroCompte ASC
            """)
    List<CompteBancaireEntity> findAllFiltered(
            @Param("uniteCode") String uniteCode,
            @Param("actif") Boolean actif);

    Optional<CompteBancaireEntity> findByNumeroCompteIgnoreCase(String numeroCompte);

    boolean existsByNumeroCompteIgnoreCase(String numeroCompte);

    boolean existsByNumeroCompteIgnoreCaseAndIdNot(String numeroCompte, UUID id);

    long countByBanqueId(UUID banqueId);
}
