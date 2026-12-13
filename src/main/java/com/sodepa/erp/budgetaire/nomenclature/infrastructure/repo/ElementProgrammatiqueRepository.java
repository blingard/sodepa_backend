package com.sodepa.erp.budgetaire.nomenclature.infrastructure.repo;

import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Accès aux éléments de la nomenclature budgétaire. */
public interface ElementProgrammatiqueRepository extends JpaRepository<ElementProgrammatiqueEntity, UUID> {

    /** Vrai si le code est déjà pris, par un élément actif ou désactivé. */
    boolean existsByCode(String code);

    /** Vrai si l'élément a encore au moins un enfant actif. */
    boolean existsByParentIdAndActifTrue(UUID parentId);

    /** Enfants, actifs ou non, de ces éléments : sert à parcourir une branche niveau par niveau. */
    List<ElementProgrammatiqueEntity> findByParentIdIn(Collection<UUID> parentIds);

    /** Éléments encore actifs dont le retrait, programmé par un plan de codification, est échu. */
    List<ElementProgrammatiqueEntity> findByActifTrueAndRetraitPrevuLeLessThanEqual(LocalDate date);
}
