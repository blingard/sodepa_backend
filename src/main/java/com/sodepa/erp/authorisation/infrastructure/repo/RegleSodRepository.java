package com.sodepa.erp.authorisation.infrastructure.repo;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.sodepa.erp.authorisation.infrastructure.entities.RegleSodEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt Spring Data JPA assurant les opérations de persistance et d'interrogation pour regle sod (AUTHORISATION).
 */
@Repository
public interface RegleSodRepository extends JpaRepository<RegleSodEntity, UUID> {
    Optional<RegleSodEntity> findByCodeRegleIgnoreCase(String codeRegle);
    List<RegleSodEntity> findByActifTrueOrderByCodeRegleAsc();

    /**
     * Règles actives qui opposent les mêmes deux éléments, dans un ordre ou
     * dans l'autre, pour le même type : [id, code — libellé]. L'ordre est
     * celui des octets ({@code COLLATE "C"}), comme {@code String.compareTo}.
     */
    @Query(value = "SELECT CAST(id AS varchar), code_regle || ' — ' || libelle FROM iam_matrice_sod WHERE actif"
            + " AND sodepa_cle(type_incompatibilite) || '|' || least(sodepa_cle(element_a) COLLATE \"C\","
            + " sodepa_cle(element_b) COLLATE \"C\") || '|' || greatest(sodepa_cle(element_a) COLLATE \"C\","
            + " sodepa_cle(element_b) COLLATE \"C\") = :cle", nativeQuery = true)
    List<Object[]> memesElements(@Param("cle") String cle);

    boolean existsByCodeRegleIgnoreCase(String codeRegle);
}
