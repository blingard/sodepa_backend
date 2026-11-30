package com.sodepa.erp.budgetaire.ligne.infrastructure.repo;

import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.ligne.infrastructure.entities.LigneBudgetaireEntity;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.UUID;

/** Accès aux lignes budgétaires. */
public interface LigneBudgetaireRepository extends JpaRepository<LigneBudgetaireEntity, UUID> {

    /** Vrai si la combinaison existe déjà dans l'exercice. */
    boolean existsByExerciceIdAndStructureIdAndElementIdAndNatureId(UUID exerciceId, UUID structureId, UUID elementId,
                                                                    UUID natureId);

    /** Vrai si l'un de ces éléments porte déjà une ligne de la structure dans l'exercice. */
    boolean existsByExerciceIdAndStructureIdAndElementIdIn(UUID exerciceId, UUID structureId,
                                                           Collection<UUID> elementIds);

    /**
     * Lignes d'un exercice, triées par élément, structure puis nature ; un
     * filtre absent ne restreint rien.
     */
    @Query(value = "select l from LigneBudgetaireEntity l"
            + " join ElementProgrammatiqueEntity e on e.id = l.elementId"
            + " join NatureBudgetaireEntity n on n.id = l.natureId"
            + " join StructureBudgetaireEntity s on s.id = l.structureId"
            + " join UniteOrganisationnelleEntity u on u.id = s.uniteId"
            + " where l.exerciceId = :exerciceId"
            + " and (:structureId is null or l.structureId = :structureId)"
            + " and (:elementId is null or l.elementId = :elementId)"
            + " and (:natureId is null or l.natureId = :natureId)"
            + " and (:sourceId is null or l.sourceId = :sourceId)"
            + " and (:section is null or n.section = :section)"
            + " order by e.code, u.code, n.code",
            countQuery = "select count(l) from LigneBudgetaireEntity l"
                    + " join NatureBudgetaireEntity n on n.id = l.natureId"
                    + " where l.exerciceId = :exerciceId"
                    + " and (:structureId is null or l.structureId = :structureId)"
                    + " and (:elementId is null or l.elementId = :elementId)"
                    + " and (:natureId is null or l.natureId = :natureId)"
                    + " and (:sourceId is null or l.sourceId = :sourceId)"
                    + " and (:section is null or n.section = :section)")
    Page<LigneBudgetaireEntity> rechercher(@Param("exerciceId") UUID exerciceId,
                                           @Param("structureId") UUID structureId,
                                           @Param("elementId") UUID elementId,
                                           @Param("natureId") UUID natureId,
                                           @Param("sourceId") UUID sourceId,
                                           @Param("section") SectionBudgetaire section,
                                           Pageable pageable);

    // ─── Usage des référentiels ─────────────────────────────────────────────

    @Query("select count(l) > 0 from LigneBudgetaireEntity l, ExerciceBudgetaireEntity x"
            + " where x.id = l.exerciceId and x.etat in :etats and l.elementId in :elementIds")
    boolean elementsCites(@Param("elementIds") Collection<UUID> elementIds,
                          @Param("etats") Collection<EtatExercice> etats);

    @Query("select count(l) > 0 from LigneBudgetaireEntity l, ExerciceBudgetaireEntity x"
            + " where x.id = l.exerciceId and x.etat in :etats and l.structureId = :structureId")
    boolean structureCitee(@Param("structureId") UUID structureId, @Param("etats") Collection<EtatExercice> etats);

    @Query("select count(l) > 0 from LigneBudgetaireEntity l, ExerciceBudgetaireEntity x"
            + " where x.id = l.exerciceId and x.etat in :etats and l.natureId = :natureId")
    boolean natureCitee(@Param("natureId") UUID natureId, @Param("etats") Collection<EtatExercice> etats);

    @Query("select count(l) > 0 from LigneBudgetaireEntity l, ExerciceBudgetaireEntity x"
            + " where x.id = l.exerciceId and x.etat in :etats and l.sourceId = :sourceId")
    boolean sourceCitee(@Param("sourceId") UUID sourceId, @Param("etats") Collection<EtatExercice> etats);
}
