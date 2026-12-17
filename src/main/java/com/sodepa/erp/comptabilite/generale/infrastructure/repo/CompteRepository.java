package com.sodepa.erp.comptabilite.generale.infrastructure.repo;

import com.sodepa.erp.comptabilite.generale.infrastructure.entities.CompteEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt Spring Data JPA pour l'accès aux données et la persistance de `CompteRepository`.
 */
@Repository
public interface CompteRepository extends JpaRepository<CompteEntity, UUID> {
    Optional<CompteEntity> findByCode(String code);
    boolean existsByCode(String code);
    boolean existsByNiveau(Integer niveau);

    /** Comptes dont le code ou l'intitulé contient la recherche (tous si elle est vide), par code. */
    List<CompteEntity> findByCodeContainingIgnoreCaseOrIntituleContainingIgnoreCaseOrderByCodeAsc(
            String code, String intitule, Pageable pageable);

    /** Comptes de même numéro, aux espaces et à la casse près : [id, numéro — intitulé]. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT CAST(id AS varchar), code || ' — ' || intitule FROM comptes"
            + " WHERE sodepa_cle(code) = :cle", nativeQuery = true)
    java.util.List<Object[]> memeNumero(@org.springframework.data.repository.query.Param("cle") String cle);
}
