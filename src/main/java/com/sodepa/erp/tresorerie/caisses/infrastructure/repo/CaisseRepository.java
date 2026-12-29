package com.sodepa.erp.tresorerie.caisses.infrastructure.repo;

import com.sodepa.erp.tresorerie.caisses.infrastructure.entities.CaisseEntity;
import com.sodepa.erp.tresorerie.caisses.infrastructure.entities.TypeCaisse;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface CaisseRepository extends JpaRepository<CaisseEntity, UUID> {

    @Query("""
            SELECT c FROM CaisseEntity c
            WHERE (:uniteCode = '' OR UPPER(c.uniteOrganisationnelleCode) = :uniteCode)
              AND (:typeCaisse IS NULL OR c.typeCaisse = :typeCaisse)
              AND (:actif IS NULL OR c.actif = :actif)
            ORDER BY c.uniteOrganisationnelleCode ASC, c.typeCaisse ASC, c.code ASC
            """)
    List<CaisseEntity> findAllFiltered(
            @Param("uniteCode") String uniteCode,
            @Param("typeCaisse") TypeCaisse typeCaisse,
            @Param("actif") Boolean actif);

    Optional<CaisseEntity> findByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCaseAndIdNot(String code, UUID id);
}
