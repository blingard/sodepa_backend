package com.sodepa.erp.achats.infrastructure.repo;

import com.sodepa.erp.achats.infrastructure.entities.MarcheDossierEntity;
import com.sodepa.erp.achats.infrastructure.entities.StatutMarcheDossier;
import com.sodepa.erp.achats.infrastructure.entities.TypeProcedureAchat;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt Spring Data JPA pour l'accès aux données et la persistance de `MarcheDossierRepository`.
 */
@Repository
public interface MarcheDossierRepository extends JpaRepository<MarcheDossierEntity, UUID> {
    Optional<MarcheDossierEntity> findByNumeroDossier(String numeroDossier);
    Page<MarcheDossierEntity> findByTypeProcedure(TypeProcedureAchat type, Pageable pageable);
    /** Autre dossier de ce besoin dans l'un de ces états. */
    boolean existsByExpressionBesoinIdAndStatutInAndIdNot(UUID expressionBesoinId, Collection<StatutMarcheDossier> statuts,
                                                         UUID id);
    Page<MarcheDossierEntity> findByStatut(StatutMarcheDossier statut, Pageable pageable);

    @Query("SELECT d FROM MarcheDossierEntity d WHERE d.expressionBesoin IS NULL OR d.expressionBesoin.uniteOrganisationnelle.materializedPath LIKE CONCAT(:pathPrefix, '%') ORDER BY d.dateCreation DESC")
    List<MarcheDossierEntity> findByExpressionBesoinMaterializedPathStartingWith(@Param("pathPrefix") String pathPrefix);

    /**
     * Dossiers non annulés du fournisseur pour cette expression de besoin, ou,
     * sans expression, de même objet (à la casse, aux accents et aux espaces
     * près) : [id, numéro — objet].
     *
     * @param fournisseur identifiant du fournisseur, en texte
     * @param besoin      identifiant de l'expression de besoin, vide sans elle
     * @param objet       objet normalisé, comparé seulement sans expression de besoin
     */
    @Query(value = "SELECT CAST(id AS varchar), numero_dossier || ' — ' || objet FROM marche_dossiers"
            + " WHERE CAST(fournisseur_id AS varchar) = :fournisseur AND statut <> 'ANNULE'"
            + " AND ((:besoin <> '' AND CAST(expression_besoin_id AS varchar) = :besoin)"
            + " OR (:besoin = '' AND sodepa_cle(objet) = :objet))", nativeQuery = true)
    List<Object[]> memeDossier(@Param("fournisseur") String fournisseur, @Param("besoin") String besoin,
                               @Param("objet") String objet);
}
