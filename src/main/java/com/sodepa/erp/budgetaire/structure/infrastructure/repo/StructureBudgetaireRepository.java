package com.sodepa.erp.budgetaire.structure.infrastructure.repo;

import com.sodepa.erp.budgetaire.structure.infrastructure.entities.StructureBudgetaireEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Accès aux structures budgétaires. */
public interface StructureBudgetaireRepository extends JpaRepository<StructureBudgetaireEntity, UUID> {

    /** Vrai si l'unité est déjà déclarée, structure active ou désactivée. */
    boolean existsByUniteId(UUID uniteId);

    Page<StructureBudgetaireEntity> findAllByActifTrue(Pageable pageable);

    /** Structures actives : il y en a quelques dizaines au plus, lues d'un bloc pour les règles d'englobement. */
    List<StructureBudgetaireEntity> findAllByActifTrue();

    /** Structure déjà déclarée pour cette unité, l'unité écrite comme dans la clé de doublon : [id, libellé]. */
    @Query(value = "SELECT CAST(s.id AS varchar), coalesce(u.code || ' — ' || u.intitule, CAST(s.unite_id AS varchar))"
            + " FROM budget_structure s LEFT JOIN unites_organisationnelles u ON u.id = s.unite_id"
            + " WHERE CAST(s.unite_id AS varchar) = :cle", nativeQuery = true)
    List<Object[]> memeUnite(@Param("cle") String cle);

    /** Unité de chaque structure : {@code [structure, code de l'unité, intitulé]}. */
    @Query("select s.id, u.code, u.intitule from StructureBudgetaireEntity s"
            + " join UniteOrganisationnelleEntity u on u.id = s.uniteId where s.id in :ids")
    List<Object[]> intitules(@Param("ids") Collection<UUID> ids);
}
