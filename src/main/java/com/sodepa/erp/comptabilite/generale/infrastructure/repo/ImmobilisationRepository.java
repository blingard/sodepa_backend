package com.sodepa.erp.comptabilite.generale.infrastructure.repo;

import com.sodepa.erp.comptabilite.generale.infrastructure.entities.ImmobilisationEntity;
import com.sodepa.erp.utils.StatutImmobilisation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt Spring Data JPA pour l'accès aux données et la persistance de `ImmobilisationRepository`.
 */
@Repository
public interface ImmobilisationRepository extends JpaRepository<ImmobilisationEntity, UUID> {
    Optional<ImmobilisationEntity> findByCode(String code);

    /**
     * Registre des immobilisations, filtré au besoin.
     *
     * <p>
     * Les deux critères sont facultatifs et se combinent : un paramètre
     * {@code null} ne restreint rien. Écrit en JPQL plutôt qu'en méthode
     * dérivée, dont il aurait fallu quatre variantes pour couvrir les mêmes
     * combinaisons.
     * </p>
     *
     * @param recherche fragment cherché dans le code ou la désignation, déjà en minuscules
     * @param statut état du bien, ou {@code null} pour tous
     */
    @Query("""
            SELECT i FROM ImmobilisationEntity i
            WHERE (:recherche IS NULL
                   OR LOWER(i.code) LIKE %:recherche%
                   OR LOWER(i.designation) LIKE %:recherche%)
              AND (:statut IS NULL OR i.statut = :statut)
            """)
    Page<ImmobilisationEntity> rechercher(
            @Param("recherche") String recherche,
            @Param("statut") StatutImmobilisation statut,
            Pageable pageable);

    /** Immobilisations de même désignation acquises le même jour : [id, code — désignation]. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT CAST(id AS varchar), code || ' — ' || designation FROM immobilisations"
            + " WHERE sodepa_cle(designation) || '|' || to_char(date_acquisition, 'YYYY-MM-DD') = :cle", nativeQuery = true)
    java.util.List<Object[]> memeBienMemeDate(@org.springframework.data.repository.query.Param("cle") String cle);
}
