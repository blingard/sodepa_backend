package com.sodepa.erp.achats.infrastructure.repo;

import com.sodepa.erp.achats.infrastructure.entities.FournisseurEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt Spring Data JPA pour les fournisseurs du module Achats.
 */
@Repository
public interface FournisseurRepository extends JpaRepository<FournisseurEntity, UUID> {

    Optional<FournisseurEntity> findByCode(String code);

    List<FournisseurEntity> findByAgreeSodepaTrueAndActifTrue();

    List<FournisseurEntity> findByActifTrue();

    boolean existsByNumeroContribuableIgnoreCase(String numeroContribuable);

    /**
     * Fournisseurs de même raison sociale, ou de même numéro de contribuable
     * quand il est saisi, à la casse, aux accents et aux espaces près :
     * [id, code — raison sociale].
     *
     * @param raisonSociale raison sociale normalisée ({@code CleMetier})
     * @param niu           numéro de contribuable normalisé, vide s'il n'est pas saisi
     */
    @org.springframework.data.jpa.repository.Query(value = "SELECT CAST(id AS varchar), code || ' — ' || raison_sociale"
            + " FROM achat_fournisseurs WHERE sodepa_cle(raison_sociale) = :raisonSociale"
            + " OR (:niu <> '' AND sodepa_cle(numero_contribuable) = :niu)", nativeQuery = true)
    List<Object[]> memeFournisseur(@org.springframework.data.repository.query.Param("raisonSociale") String raisonSociale,
                                   @org.springframework.data.repository.query.Param("niu") String niu);
}
