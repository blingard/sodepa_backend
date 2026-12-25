package com.sodepa.erp.comptabilite.generale.infrastructure.repo;

import com.sodepa.erp.comptabilite.generale.infrastructure.entities.TiersEntity;
import com.sodepa.erp.utils.TypeTiers;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt Spring Data JPA pour la gestion du référentiel unifié des tiers et partenaires (REF-05).
 */
@Repository
public interface TiersRepository extends JpaRepository<TiersEntity, UUID> {

    Optional<TiersEntity> findByCode(String code);

    Optional<TiersEntity> findByIdAndActifIsTrue(UUID id);

    List<TiersEntity> findAllByActifIsTrueOrderByRaisonSocialeAsc();

    List<TiersEntity> findByTypeTiersAndActifIsTrueOrderByRaisonSocialeAsc(TypeTiers typeTiers);

    boolean existsByNumeroContribuableIgnoreCase(String numeroContribuable);

    boolean existsByRaisonSocialeIgnoreCase(String raisonSociale);

    /** Tiers de même raison sociale, à la casse, aux accents et aux espaces près : [id, code — raison sociale]. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT CAST(id AS varchar), code || ' — ' || intitule FROM tiers"
            + " WHERE sodepa_cle(intitule) = :cle", nativeQuery = true)
    java.util.List<Object[]> memeRaisonSociale(@org.springframework.data.repository.query.Param("cle") String cle);

    /**
     * Fiches dont le code ou le libellé contient le terme (sans casse, accents
     * ni espaces superflus, voir {@code sodepa_cle}), ou dont l'identifiant est le terme.
     *
     * @param motif terme normalisé entouré de {@code %}
     * @param brut  terme tel que saisi, comparé à l'identifiant
     */
    @org.springframework.data.jpa.repository.Query("select e from TiersEntity e "
            + "where cast(function('sodepa_cle', e.code) as String) like :motif "
            + "or cast(function('sodepa_cle', e.raisonSociale) as String) like :motif "
            + "or cast(e.id as String) = :brut")
    org.springframework.data.domain.Page<TiersEntity> rechercher(
            @org.springframework.data.repository.query.Param("motif") String motif,
            @org.springframework.data.repository.query.Param("brut") String brut,
            org.springframework.data.domain.Pageable pageable);
}
