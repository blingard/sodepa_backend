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
}
