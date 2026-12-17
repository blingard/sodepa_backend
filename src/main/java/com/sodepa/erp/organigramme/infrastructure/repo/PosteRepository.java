package com.sodepa.erp.organigramme.infrastructure.repo;

import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutPoste;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt Spring Data JPA pour l'accès aux données et la persistance de `PosteRepository`.
 */
@Repository
public interface PosteRepository extends JpaRepository<PosteEntity, UUID> {

    Optional<PosteEntity> findByCodePoste(String codePoste);

    boolean existsByCodePoste(String codePoste);

    List<PosteEntity> findByUniteOrganisationnelleId(UUID uniteId);

    List<PosteEntity> findByPosteSuperieurId(UUID posteId);

    List<PosteEntity> findAllByStatut(StatutPoste statut);

    /** Postes hors statut exclu dont le code ou l'intitulé contient la recherche (tous si elle est vide), par code. */
    @Query("SELECT p FROM PosteEntity p WHERE p.statut <> :exclu AND (LOWER(p.codePoste) LIKE LOWER(CONCAT('%', :recherche, '%')) "
            + "OR LOWER(p.intitule) LIKE LOWER(CONCAT('%', :recherche, '%'))) ORDER BY p.codePoste ASC")
    List<PosteEntity> rechercherParCodeOuIntitule(@Param("recherche") String recherche,
                                                  @Param("exclu") StatutPoste exclu, Pageable pageable);

    /** Postes non supprimés de même intitulé dans la même unité, à la casse et aux accents près : [id, code — intitulé]. */
    @Query(value = "SELECT CAST(id AS varchar), code_poste || ' — ' || intitule FROM postes"
            + " WHERE statut <> 'SUPPRIME' AND CAST(unite_id AS varchar) || '|' || sodepa_cle(intitule) = :cle",
            nativeQuery = true)
    List<Object[]> memeIntituleDansLUnite(@Param("cle") String cle);
}
