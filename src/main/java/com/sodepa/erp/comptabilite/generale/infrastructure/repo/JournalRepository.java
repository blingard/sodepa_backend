package com.sodepa.erp.comptabilite.generale.infrastructure.repo;

import com.sodepa.erp.comptabilite.generale.infrastructure.entities.JournalEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;
import java.util.UUID;

import com.sodepa.erp.utils.CodeJournal;

/**
 * Dépôt Spring Data JPA pour l'accès aux données et la persistance de `JournalRepository`.
 */
@Repository
public interface JournalRepository extends JpaRepository<JournalEntity, UUID> {
    Optional<JournalEntity> findByCode(CodeJournal code);

    /** Journaux de même code : [id, code — intitulé]. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT CAST(id AS varchar), code || ' — ' || intitule FROM journaux"
            + " WHERE sodepa_cle(code) = :cle", nativeQuery = true)
    java.util.List<Object[]> memeCode(@org.springframework.data.repository.query.Param("cle") String cle);

    /**
     * Fiches dont le code ou le libellé contient le terme (sans casse, accents
     * ni espaces superflus, voir {@code sodepa_cle}), ou dont l'identifiant est le terme.
     *
     * @param motif terme normalisé entouré de {@code %}
     * @param brut  terme tel que saisi, comparé à l'identifiant
     */
    @org.springframework.data.jpa.repository.Query("select e from JournalEntity e "
            + "where cast(function('sodepa_cle', cast(e.code as String)) as String) like :motif "
            + "or cast(function('sodepa_cle', e.intitule) as String) like :motif "
            + "or cast(e.id as String) = :brut")
    org.springframework.data.domain.Page<JournalEntity> rechercher(
            @org.springframework.data.repository.query.Param("motif") String motif,
            @org.springframework.data.repository.query.Param("brut") String brut,
            org.springframework.data.domain.Pageable pageable);
}
