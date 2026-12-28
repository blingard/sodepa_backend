package com.sodepa.erp.budgetaire.nomenclature.infrastructure.repo;

import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Accès aux éléments de la nomenclature budgétaire. */
public interface ElementProgrammatiqueRepository extends JpaRepository<ElementProgrammatiqueEntity, UUID> {

    /** Vrai si le code est déjà pris, par un élément actif ou désactivé. */
    boolean existsByCode(String code);

    java.util.Optional<ElementProgrammatiqueEntity> findByCode(String code);

    /** Vrai si l'élément a encore au moins un enfant actif. */
    boolean existsByParentIdAndActifTrue(UUID parentId);

    /** Enfants, actifs ou non, d'un élément : leur nombre donne le rang du suivant. */
    long countByParentId(UUID parentId);

    /** Programmes, actifs ou non, dont le code commence ainsi (l'année) : leur nombre donne le rang du suivant. */
    long countByParentIdIsNullAndCodeStartingWith(String prefixe);

    /**
     * Éléments de même libellé sous le même parent (ou parmi les programmes),
     * à la casse, aux accents et aux espaces près, la clé étant
     * {@code parent|libellé} ({@code racine} pour un programme) : [id, code — libellé].
     */
    @Query(value = "SELECT CAST(id AS varchar), code || ' — ' || libelle FROM budget_element_programmatique"
            + " WHERE coalesce(CAST(parent_id AS varchar), 'racine') || '|' || sodepa_cle(libelle) = :cle",
            nativeQuery = true)
    List<Object[]> memeLibelleSousLeMemeParent(@Param("cle") String cle);

    /** Enfants, actifs ou non, de ces éléments : sert à parcourir une branche niveau par niveau. */
    List<ElementProgrammatiqueEntity> findByParentIdIn(Collection<UUID> parentIds);

    /** Éléments encore actifs dont le retrait, programmé par un plan de codification, est échu. */
    List<ElementProgrammatiqueEntity> findByActifTrueAndRetraitPrevuLeLessThanEqual(LocalDate date);
}
