package com.sodepa.erp.budgetaire.ligne.infrastructure.repo;

import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.ligne.application.LigneSuivie;
import com.sodepa.erp.budgetaire.ligne.infrastructure.entities.LigneBudgetaireEntity;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Accès aux lignes budgétaires. */
public interface LigneBudgetaireRepository extends JpaRepository<LigneBudgetaireEntity, UUID> {

    /** Vrai si l'exercice a au moins une ligne : un budget vide ne s'approuve pas (US-BUD-102). */
    boolean existsByExerciceId(UUID exerciceId);

    /**
     * Lignes de l'exercice dont le crédit initial dépasse le seuil, dans
     * l'ordre des identifiants : la décision exécutoire ouvre les lignes à
     * crédit non nul (US-BUD-103).
     */
    List<LigneBudgetaireEntity> findByExerciceIdAndCreditInitialGreaterThanOrderById(UUID exerciceId, long seuil);

    /**
     * Lignes de l'exercice dont une dimension est désactivée : chaque rang est
     * {@code [code élément, code unité, code nature, structure active,
     * élément actif, nature active, source active (null sans source)]}.
     *
     * <p>Avant la décision exécutoire, rien n'empêche de désactiver une
     * dimension citée par une ligne ; la décision le vérifie (US-BUD-103).</p>
     */
    @Query("select e.code, u.code, n.code, s.actif, e.actif, n.actif, src.actif from LigneBudgetaireEntity l"
            + " join StructureBudgetaireEntity s on s.id = l.structureId"
            + " join UniteOrganisationnelleEntity u on u.id = s.uniteId"
            + " join ElementProgrammatiqueEntity e on e.id = l.elementId"
            + " join NatureBudgetaireEntity n on n.id = l.natureId"
            + " left join SourceFinancementEntity src on src.id = l.sourceId"
            + " where l.exerciceId = :exerciceId"
            + " and (s.actif = false or e.actif = false or n.actif = false or src.actif = false)"
            + " order by e.code, u.code, n.code")
    List<Object[]> dimensionsInactives(@Param("exerciceId") UUID exerciceId);

    /** Toutes les lignes d'un exercice : l'import du budget les confronte au fichier (US-BUD-111). */
    List<LigneBudgetaireEntity> findByExerciceId(UUID exerciceId);

    /** Vrai si la combinaison existe déjà dans l'exercice. */
    boolean existsByExerciceIdAndStructureIdAndElementIdAndNatureId(UUID exerciceId, UUID structureId, UUID elementId,
                                                                    UUID natureId);

    /**
     * Ligne de cette combinaison, écrite comme dans la clé de doublon
     * ({@code exercice|structure|élément|nature}) : [id, élément × nature].
     */
    @Query(value = "SELECT CAST(l.id AS varchar), coalesce(e.code, '?') || ' × ' || coalesce(n.code, '?')"
            + " FROM budget_ligne l"
            + " LEFT JOIN budget_element_programmatique e ON e.id = l.element_id"
            + " LEFT JOIN budget_nature n ON n.id = l.nature_id"
            + " WHERE CAST(l.exercice_id AS varchar) || '|' || CAST(l.structure_id AS varchar) || '|'"
            + " || CAST(l.element_id AS varchar) || '|' || CAST(l.nature_id AS varchar) = :cle", nativeQuery = true)
    List<Object[]> memeCombinaison(@Param("cle") String cle);

    /** Vrai si l'un de ces éléments porte déjà une ligne de la structure dans l'exercice. */
    boolean existsByExerciceIdAndStructureIdAndElementIdIn(UUID exerciceId, UUID structureId,
                                                           Collection<UUID> elementIds);

    /**
     * Lignes d'un exercice, triées par élément, structure puis nature ; un
     * filtre absent ne restreint rien. Le périmètre de l'utilisateur
     * ({@code toutes} ou {@code structures}) s'ajoute aux filtres.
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
            + " and (:toutes = true or l.structureId in :structures)"
            + " order by e.code, u.code, n.code",
            countQuery = "select count(l) from LigneBudgetaireEntity l"
                    + " join NatureBudgetaireEntity n on n.id = l.natureId"
                    + " where l.exerciceId = :exerciceId"
                    + " and (:structureId is null or l.structureId = :structureId)"
                    + " and (:elementId is null or l.elementId = :elementId)"
                    + " and (:natureId is null or l.natureId = :natureId)"
                    + " and (:sourceId is null or l.sourceId = :sourceId)"
                    + " and (:section is null or n.section = :section)"
                    + " and (:toutes = true or l.structureId in :structures)")
    Page<LigneBudgetaireEntity> rechercher(@Param("exerciceId") UUID exerciceId,
                                           @Param("structureId") UUID structureId,
                                           @Param("elementId") UUID elementId,
                                           @Param("natureId") UUID natureId,
                                           @Param("sourceId") UUID sourceId,
                                           @Param("section") SectionBudgetaire section,
                                           @Param("toutes") boolean toutes,
                                           @Param("structures") Collection<UUID> structures,
                                           Pageable pageable);

    /**
     * Nombre de lignes et crédit initial cumulé par section et par sens, avec
     * les mêmes filtres que {@link #rechercher} : chaque rang est
     * {@code [SectionBudgetaire, SensBudgetaire, Long nombre, Long credit]}.
     * Le sens compte : l'investissement porte des dépenses et des recettes.
     */
    @Query("select n.section, n.sens, count(l), coalesce(sum(l.creditInitial), 0) from LigneBudgetaireEntity l"
            + " join NatureBudgetaireEntity n on n.id = l.natureId"
            + " where l.exerciceId = :exerciceId"
            + " and (:structureId is null or l.structureId = :structureId)"
            + " and (:elementId is null or l.elementId = :elementId)"
            + " and (:natureId is null or l.natureId = :natureId)"
            + " and (:sourceId is null or l.sourceId = :sourceId)"
            + " and (:section is null or n.section = :section)"
            + " and (:toutes = true or l.structureId in :structures)"
            + " group by n.section, n.sens")
    List<Object[]> totauxParSection(@Param("exerciceId") UUID exerciceId,
                                    @Param("structureId") UUID structureId,
                                    @Param("elementId") UUID elementId,
                                    @Param("natureId") UUID natureId,
                                    @Param("sourceId") UUID sourceId,
                                    @Param("section") SectionBudgetaire section,
                                    @Param("toutes") boolean toutes,
                                    @Param("structures") Collection<UUID> structures);

    /**
     * Lignes d'un exercice avec leurs compteurs, dans le périmètre : chaque
     * rang est {@code [ligne, structure, élément, nature, source, sens, crédit
     * initial, crédit ouvert, mis de côté, engagé, liquidé, payé, réalisé]},
     * les compteurs {@code null} pour une ligne sans mouvement (US-BUD-224).
     */
    @Query("select l.id, l.structureId, l.elementId, l.natureId, l.sourceId, n.sens, l.creditInitial,"
            + " s.creditOuvert, s.misDeCote, s.engage, s.liquide, s.paye, s.realise from LigneBudgetaireEntity l"
            + " join NatureBudgetaireEntity n on n.id = l.natureId"
            + " left join SituationLigneEntity s on s.ligneId = l.id"
            + " where l.exerciceId = :exerciceId"
            + " and (:structureId is null or l.structureId = :structureId)"
            + " and (:natureId is null or l.natureId = :natureId)"
            + " and (:sourceId is null or l.sourceId = :sourceId)"
            + " and (:section is null or n.section = :section)"
            + " and (:toutes = true or l.structureId in :structures)")
    List<Object[]> situations(@Param("exerciceId") UUID exerciceId, @Param("structureId") UUID structureId,
                              @Param("natureId") UUID natureId, @Param("sourceId") UUID sourceId,
                              @Param("section") SectionBudgetaire section, @Param("toutes") boolean toutes,
                              @Param("structures") Collection<UUID> structures);

    /** Colonnes de {@link LigneSuivie}. */
    String SUIVIE = "select new com.sodepa.erp.budgetaire.ligne.application.LigneSuivie(l.id, l.structureId, u.intitule,"
            + " e.id, e.code, e.libelle, n.id, n.code, n.libelle, n.sens, l.creditInitial) from LigneBudgetaireEntity l"
            + " join ElementProgrammatiqueEntity e on e.id = l.elementId"
            + " join NatureBudgetaireEntity n on n.id = l.natureId"
            + " join StructureBudgetaireEntity s on s.id = l.structureId"
            + " join UniteOrganisationnelleEntity u on u.id = s.uniteId";

    /** Lignes d'un exercice pour un état, dans le périmètre ; un filtre nul ne restreint rien. */
    @Query(SUIVIE + " where l.exerciceId = :exerciceId and (:structureId is null or l.structureId = :structureId)"
            + " and (:sens is null or n.sens = :sens) and (:toutes = true or l.structureId in :structures)"
            + " order by u.intitule, e.code, n.code")
    List<LigneSuivie> suivies(@Param("exerciceId") UUID exerciceId, @Param("structureId") UUID structureId,
                              @Param("sens") SensBudgetaire sens, @Param("toutes") boolean toutes,
                              @Param("structures") Collection<UUID> structures);

    @Query(SUIVIE + " where l.id in :ids")
    List<LigneSuivie> suivies(@Param("ids") Collection<UUID> ids);

    /**
     * Vrai si une ligne d'un exercice dans l'un de ces états porte cette
     * référence : son identifiant, ou ses codes « élément × nature »,
     * éventuellement précédés du code de l'unité de la structure. La
     * référence arrive compactée ({@code [a-z0-9]} seulement, voir
     * {@code LignesImputablesAdapter}) ; les codes le sont de même en base.
     * Une ligne de recette n'impute aucune dépense : elle n'est jamais rendue.
     */
    @Query(value = "SELECT count(*) > 0 FROM budget_ligne l"
            + " JOIN budget_exercice x ON x.id = l.exercice_id"
            + " JOIN budget_element_programmatique e ON e.id = l.element_id"
            + " JOIN budget_nature n ON n.id = l.nature_id AND n.sens = 'DEPENSE'"
            + " LEFT JOIN budget_structure s ON s.id = l.structure_id"
            + " LEFT JOIN unites_organisationnelles u ON u.id = s.unite_id"
            + " WHERE (x.etat IN (:etats) OR (x.etat <> 'CLOS' AND EXISTS (SELECT 1 FROM budget_regime_transitoire r"
            + " WHERE r.exercice_id = x.id AND r.leve_le IS NULL)))"
            + " AND (CAST(l.id AS varchar) = :identifiant"
            + " OR regexp_replace(sodepa_cle(e.code || n.code), '[^a-z0-9]', '', 'g') = :reference"
            + " OR regexp_replace(sodepa_cle(coalesce(u.code, '') || e.code || n.code), '[^a-z0-9]', '', 'g') = :reference)",
            nativeQuery = true)
    boolean referenceImputable(@Param("identifiant") String identifiant, @Param("reference") String reference,
                               @Param("etats") Collection<String> etats);

    /**
     * Nombre de lignes, d'exercices dans l'un de ces états, que désigne une
     * référence : même critère que {@link #referenceImputable}. Plus d'une
     * ligne : la référence est ambiguë.
     */
    @Query(value = "SELECT count(DISTINCT l.id) FROM budget_ligne l"
            + " JOIN budget_exercice x ON x.id = l.exercice_id"
            + " JOIN budget_element_programmatique e ON e.id = l.element_id"
            + " JOIN budget_nature n ON n.id = l.nature_id AND n.sens = 'DEPENSE'"
            + " LEFT JOIN budget_structure s ON s.id = l.structure_id"
            + " LEFT JOIN unites_organisationnelles u ON u.id = s.unite_id"
            + " WHERE (x.etat IN (:etats) OR (x.etat <> 'CLOS' AND EXISTS (SELECT 1 FROM budget_regime_transitoire r"
            + " WHERE r.exercice_id = x.id AND r.leve_le IS NULL)))"
            + " AND (CAST(l.id AS varchar) = :identifiant"
            + " OR regexp_replace(sodepa_cle(e.code || n.code), '[^a-z0-9]', '', 'g') = :reference"
            + " OR regexp_replace(sodepa_cle(coalesce(u.code, '') || e.code || n.code), '[^a-z0-9]', '', 'g') = :reference)",
            nativeQuery = true)
    long compterReferenceImputable(@Param("identifiant") String identifiant, @Param("reference") String reference,
                                   @Param("etats") Collection<String> etats);

    /**
     * La ligne de cet identifiant si son exercice est dans l'un de ces états,
     * aux colonnes de {@link #lignesImputables}.
     */
    @Query(value = "SELECT CAST(l.id AS varchar), e.code || ' × ' || n.code,"
            + " coalesce(u.code || ' — ', '') || e.libelle || ' / ' || n.libelle, x.annee,"
            + " coalesce(q.credit_ouvert - q.mis_de_cote - q.engage, 0)"
            + " FROM budget_ligne l"
            + " JOIN budget_exercice x ON x.id = l.exercice_id"
            + " JOIN budget_element_programmatique e ON e.id = l.element_id"
            + " JOIN budget_nature n ON n.id = l.nature_id AND n.sens = 'DEPENSE'"
            + " LEFT JOIN budget_structure s ON s.id = l.structure_id"
            + " LEFT JOIN unites_organisationnelles u ON u.id = s.unite_id"
            + " LEFT JOIN budget_ligne_situation q ON q.ligne_id = l.id"
            + " WHERE (x.etat IN (:etats) OR (x.etat <> 'CLOS' AND EXISTS (SELECT 1 FROM budget_regime_transitoire r"
            + " WHERE r.exercice_id = x.id AND r.leve_le IS NULL))) AND CAST(l.id AS varchar) = :id",
            nativeQuery = true)
    java.util.List<Object[]> ligneImputable(@Param("id") String id, @Param("etats") Collection<String> etats);

    /**
     * Lignes des exercices dans l'un de ces états dont les codes compactés
     * (unité, élément, nature) contiennent {@code compacte}, ou dont les
     * libellés normalisés contiennent {@code normalisee} ; toutes si
     * {@code compacte} est vide. Colonnes : identifiant, référence
     * « élément × nature », libellé, année de l'exercice, disponible. Une
     * ligne de recette n'impute aucune dépense : elle n'est pas proposée.
     */
    @Query(value = "SELECT CAST(l.id AS varchar), e.code || ' × ' || n.code,"
            + " coalesce(u.code || ' — ', '') || e.libelle || ' / ' || n.libelle, x.annee,"
            + " coalesce(q.credit_ouvert - q.mis_de_cote - q.engage, 0)"
            + " FROM budget_ligne l"
            + " JOIN budget_exercice x ON x.id = l.exercice_id"
            + " JOIN budget_element_programmatique e ON e.id = l.element_id"
            + " JOIN budget_nature n ON n.id = l.nature_id AND n.sens = 'DEPENSE'"
            + " LEFT JOIN budget_structure s ON s.id = l.structure_id"
            + " LEFT JOIN unites_organisationnelles u ON u.id = s.unite_id"
            + " LEFT JOIN budget_ligne_situation q ON q.ligne_id = l.id"
            + " WHERE (x.etat IN (:etats) OR (x.etat <> 'CLOS' AND EXISTS (SELECT 1 FROM budget_regime_transitoire r"
            + " WHERE r.exercice_id = x.id AND r.leve_le IS NULL)))"
            + " AND (:compacte = ''"
            + " OR strpos(regexp_replace(sodepa_cle(coalesce(u.code, '') || e.code || n.code), '[^a-z0-9]', '', 'g'), :compacte) > 0"
            + " OR strpos(sodepa_cle(e.libelle || ' ' || n.libelle || ' ' || coalesce(u.intitule, '')), :normalisee) > 0)"
            + " AND (:toutes = true OR l.structure_id IN (:structures))"
            + " ORDER BY x.annee DESC, e.code, n.code LIMIT :limite",
            nativeQuery = true)
    java.util.List<Object[]> lignesImputables(@Param("compacte") String compacte, @Param("normalisee") String normalisee,
                                              @Param("etats") Collection<String> etats,
                                              @Param("toutes") boolean toutes,
                                              @Param("structures") Collection<UUID> structures,
                                              @Param("limite") int limite);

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

    /** Couples (élément, année) des lignes de ces éléments sur les exercices d'année ≥ {@code anneeMin}. */
    @Query("select distinct l.elementId, x.annee from LigneBudgetaireEntity l, ExerciceBudgetaireEntity x"
            + " where x.id = l.exerciceId and x.annee >= :anneeMin and l.elementId in :elementIds")
    List<Object[]> elementsEtAnneesDepuis(@Param("elementIds") Collection<UUID> elementIds,
                                          @Param("anneeMin") int anneeMin);

    /** Éléments, parmi ceux-ci, cités par une ligne d'un exercice qui n'est pas dans cet état. */
    @Query("select distinct l.elementId from LigneBudgetaireEntity l, ExerciceBudgetaireEntity x"
            + " where x.id = l.exerciceId and x.etat <> :etat and l.elementId in :elementIds")
    List<UUID> elementsCitesHorsEtat(@Param("elementIds") Collection<UUID> elementIds,
                                     @Param("etat") EtatExercice etat);

    /** La ligne figure-t-elle au journal, même pour des montants rendus depuis ? */
    @Query("select count(m) > 0 from MouvementBudgetaireEntity m where m.ligneId = :ligne")
    boolean aDesMouvements(@Param("ligne") UUID ligneId);

    /**
     * Ce qu'affiche une dépense de ses lignes : chaque rang est {@code [ligne,
     * code élément, libellé élément, code nature, libellé nature, crédit
     * ouvert, mis de côté, engagé, structure]}, les compteurs {@code null} sans
     * mouvement.
     */
    @Query("select l.id, e.code, e.libelle, n.code, n.libelle, s.creditOuvert, s.misDeCote, s.engage, l.structureId"
            + " from LigneBudgetaireEntity l"
            + " join ElementProgrammatiqueEntity e on e.id = l.elementId"
            + " join NatureBudgetaireEntity n on n.id = l.natureId"
            + " left join SituationLigneEntity s on s.ligneId = l.id where l.id in :ids")
    List<Object[]> descriptions(@Param("ids") Collection<UUID> ids);
}
