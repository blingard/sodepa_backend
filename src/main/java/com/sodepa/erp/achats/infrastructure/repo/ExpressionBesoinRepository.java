package com.sodepa.erp.achats.infrastructure.repo;

import com.sodepa.erp.achats.infrastructure.entities.ExpressionBesoinEntity;
import com.sodepa.erp.achats.infrastructure.entities.StatutExpressionBesoin;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt Spring Data JPA pour l'accès aux données et la persistance de `ExpressionBesoinRepository`.
 */
@Repository
public interface ExpressionBesoinRepository extends JpaRepository<ExpressionBesoinEntity, UUID> {
    Optional<ExpressionBesoinEntity> findByNumero(String numero);
    Page<ExpressionBesoinEntity> findByStatut(StatutExpressionBesoin statut, Pageable pageable);
    Page<ExpressionBesoinEntity> findByUniteOrganisationnelleId(UUID uniteId, Pageable pageable);

    @Query("SELECT e FROM ExpressionBesoinEntity e WHERE e.uniteOrganisationnelle.materializedPath LIKE CONCAT(:pathPrefix, '%') ORDER BY e.dateCreation DESC")
    List<ExpressionBesoinEntity> findByMaterializedPathStartingWith(@Param("pathPrefix") String pathPrefix);

    /**
     * Expressions de besoin de l'unité, de l'année en cours et non rejetées,
     * qui portent l'un de ces articles (désignation à la casse, aux accents et
     * aux espaces près) : [id, numéro — motif].
     *
     * @param unite        identifiant de l'unité, en texte
     * @param designations désignations normalisées ({@code CleMetier})
     */
    @Query(value = "SELECT CAST(e.id AS varchar), e.numero || ' — ' || e.motif FROM achat_expressions_besoin e"
            + " WHERE CAST(e.unite_organisationnelle_id AS varchar) = :unite AND e.statut <> 'REJETEE'"
            + " AND e.date_expression >= CAST(date_trunc('year', current_date) AS date)"
            + " AND EXISTS (SELECT 1 FROM achat_expression_besoin_lignes l WHERE l.expression_besoin_id = e.id"
            + " AND sodepa_cle(l.designation) IN (:designations))", nativeQuery = true)
    List<Object[]> memeBesoin(@Param("unite") String unite, @Param("designations") java.util.Collection<String> designations);
}
