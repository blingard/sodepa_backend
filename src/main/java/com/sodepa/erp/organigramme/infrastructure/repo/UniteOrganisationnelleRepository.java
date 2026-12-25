package com.sodepa.erp.organigramme.infrastructure.repo;

import com.sodepa.erp.organigramme.infrastructure.entities.StatutUnite;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt Spring Data JPA pour l'accès aux données et la persistance de `UniteOrganisationnelleRepository`.
 */
@Repository
public interface UniteOrganisationnelleRepository extends JpaRepository<UniteOrganisationnelleEntity, UUID> {

    Optional<UniteOrganisationnelleEntity> findByCode(String code);

    boolean existsByCode(String code);

    List<UniteOrganisationnelleEntity> findByParentIsNull();

    List<UniteOrganisationnelleEntity> findByParentId(UUID parentId);

    List<UniteOrganisationnelleEntity> findAllByStatut(StatutUnite statut);

    @Query("SELECT u FROM UniteOrganisationnelleEntity u WHERE u.materializedPath LIKE CONCAT(:pathPrefix, '%') ORDER BY u.materializedPath ASC")
    List<UniteOrganisationnelleEntity> findDescendantsByPathPrefix(@Param("pathPrefix") String pathPrefix);

    /** Unités hors statut exclu dont le code ou l'intitulé contient la recherche (toutes si elle est vide), par code. */
    @Query("SELECT u FROM UniteOrganisationnelleEntity u WHERE u.statut <> :exclu AND (LOWER(u.code) LIKE LOWER(CONCAT('%', :recherche, '%')) "
            + "OR LOWER(u.intitule) LIKE LOWER(CONCAT('%', :recherche, '%'))) ORDER BY u.code ASC")
    List<UniteOrganisationnelleEntity> rechercherParCodeOuIntitule(@Param("recherche") String recherche,
                                                                   @Param("exclu") StatutUnite exclu, Pageable pageable);

    /**
     * Unités en activité de même intitulé sous le même parent (racine : parent
     * vide), à la casse et aux accents près : [id, code — intitulé].
     */
    @Query(value = "SELECT CAST(id AS varchar), code || ' — ' || intitule FROM unites_organisationnelles"
            + " WHERE statut <> 'INACTIF' AND coalesce(CAST(parent_id AS varchar), '') || '|' || sodepa_cle(intitule) = :cle",
            nativeQuery = true)
    List<Object[]> memeIntituleSousLeMemeParent(@Param("cle") String cle);
}
