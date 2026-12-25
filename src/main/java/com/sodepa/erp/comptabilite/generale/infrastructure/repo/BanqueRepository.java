package com.sodepa.erp.comptabilite.generale.infrastructure.repo;

import com.sodepa.erp.comptabilite.generale.infrastructure.entities.BanqueEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Interface d'accès aux données JPA pour l'entité BanqueEntity.
 */
@Repository
public interface BanqueRepository extends JpaRepository<BanqueEntity, UUID> {
    
    /**
     * Recherche une banque par son code unique.
     * @param code le code abrégé unique de la banque.
     * @return un optionnel contenant la banque trouvée.
     */
    Optional<BanqueEntity> findByCode(String code);

    /**
     * Recherche une banque par son nom de banque.
     * @param nom le nom de la banque.
     * @return un optionnel contenant la banque trouvée.
     */
    Optional<BanqueEntity> findByNom(String nom);

    /**
     * Recherche une banque active par son nom de banque.
     * @param id le nom de la banque.
     * @return un optionnel contenant la banque trouvée.
     */
    Optional<BanqueEntity> findByIdAndStatusIsTrue(UUID id);

    /**
     * Recherche toutes les banques active.
     * @return une liste contenant les banques trouvées.
     */
    List<BanqueEntity> findAllByStatusIsTrueOrderByNomAsc();

    /** Banques de même nom, à la casse, aux accents et aux espaces près : [id, code — nom]. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT CAST(id AS varchar), code || ' — ' || nom FROM banques"
            + " WHERE sodepa_cle(nom) = :cle", nativeQuery = true)
    java.util.List<Object[]> memeNom(@org.springframework.data.repository.query.Param("cle") String cle);

    /**
     * Fiches dont le code ou le libellé contient le terme (sans casse, accents
     * ni espaces superflus, voir {@code sodepa_cle}), ou dont l'identifiant est le terme.
     *
     * @param motif terme normalisé entouré de {@code %}
     * @param brut  terme tel que saisi, comparé à l'identifiant
     */
    @org.springframework.data.jpa.repository.Query("select e from BanqueEntity e "
            + "where cast(function('sodepa_cle', e.code) as String) like :motif "
            + "or cast(function('sodepa_cle', e.nom) as String) like :motif "
            + "or cast(e.id as String) = :brut")
    org.springframework.data.domain.Page<BanqueEntity> rechercher(
            @org.springframework.data.repository.query.Param("motif") String motif,
            @org.springframework.data.repository.query.Param("brut") String brut,
            org.springframework.data.domain.Pageable pageable);
}
