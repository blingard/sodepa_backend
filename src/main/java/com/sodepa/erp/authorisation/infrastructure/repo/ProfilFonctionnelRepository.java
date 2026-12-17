package com.sodepa.erp.authorisation.infrastructure.repo;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt Spring Data JPA assurant les opérations de persistance et d'interrogation pour profil fonctionnel (AUTHORISATION).
 */
@Repository
public interface ProfilFonctionnelRepository extends JpaRepository<ProfilFonctionnelEntity, UUID> {
    Optional<ProfilFonctionnelEntity> findByCodeIgnoreCase(String code);
    List<ProfilFonctionnelEntity> findByActifTrueOrderByCodeAsc();

    /** Profils de même libellé, à la casse et aux accents près : [id, code — libellé]. */
    @Query(value = "SELECT CAST(id AS varchar), code || ' — ' || libelle FROM iam_profils_fonctionnels"
            + " WHERE sodepa_cle(libelle) = :cle", nativeQuery = true)
    List<Object[]> memeLibelle(@Param("cle") String cle);

    boolean existsByCodeIgnoreCase(String code);
}
