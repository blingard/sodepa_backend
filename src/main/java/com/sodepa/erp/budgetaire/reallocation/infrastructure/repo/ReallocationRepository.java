package com.sodepa.erp.budgetaire.reallocation.infrastructure.repo;

import com.sodepa.erp.budgetaire.reallocation.application.ActionReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.LigneReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.NiveauReallocation;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.ReallocationEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Accès aux demandes de réallocation. */
public interface ReallocationRepository extends JpaRepository<ReallocationEntity, UUID> {

    /** Colonnes de {@link LigneReallocation} ; les compteurs valent zéro sans mouvement. */
    String LIGNE = "new com.sodepa.erp.budgetaire.reallocation.application.LigneReallocation(l.id, l.exerciceId,"
            + " l.structureId, e.code, e.libelle, n.code, n.libelle, n.sens, n.section, c.code, f.type, l.creditInitial,"
            + " coalesce(s.creditOuvert, 0L), coalesce(s.misDeCote, 0L), coalesce(s.engage, 0L))";

    /** La demande, verrouillée : deux décisions simultanées passent l'une après l'autre. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ReallocationEntity r where r.id = :id")
    Optional<ReallocationEntity> verrouiller(@Param("id") UUID id);

    /** Les lignes d'une ou plusieurs demandes, lues en base : leurs compteurs s'écrivent hors du contexte JPA. */
    @Query("select " + LIGNE + " from LigneBudgetaireEntity l"
            + " join ElementProgrammatiqueEntity e on e.id = l.elementId"
            + " join NatureBudgetaireEntity n on n.id = l.natureId"
            + " join CompteEntity c on c.id = n.compteId"
            + " left join SourceFinancementEntity f on f.id = l.sourceId"
            + " left join SituationLigneEntity s on s.ligneId = l.id where l.id in :ids")
    List<LigneReallocation> lignes(@Param("ids") Collection<UUID> ids);

    /**
     * Ce que la ligne a cédé ou doit céder dans l'exercice. Les demandes en
     * cours comptent : plusieurs petites demandes déposées ensemble
     * échapperaient sinon au seuil que leur somme dépasse.
     */
    @Query("select coalesce(sum(r.montant), 0) from ReallocationEntity r"
            + " where r.ligneSourceId = :ligne and r.etat not in :sansEffet")
    long cede(@Param("ligne") UUID ligneId, @Param("sansEffet") Collection<EtatReallocation> sansEffet);

    @Query("select r from ReallocationEntity r where r.etat in :etats"
            + " and (:exerciceId is null or r.exerciceId = :exerciceId)"
            + " and (:structureId is null or r.structureSourceId = :structureId or r.structureCibleId = :structureId)"
            + " and (:niveau is null or r.niveau = :niveau)"
            + " and (lower(r.numero) like :texte or lower(r.objet) like :texte"
            + " or lower(coalesce(r.decisionNumero, '')) like :texte"
            + " or lower(coalesce(r.resolutionReference, '')) like :texte)"
            + " and (:toutes = true or r.structureSourceId in :structures or r.structureCibleId in :structures"
            + " or r.demandeur = :moi)")
    Page<ReallocationEntity> rechercher(@Param("exerciceId") UUID exerciceId, @Param("structureId") UUID structureId,
                                        @Param("niveau") NiveauReallocation niveau,
                                        @Param("etats") Collection<EtatReallocation> etats, @Param("texte") String texte,
                                        @Param("toutes") boolean toutes, @Param("structures") Collection<UUID> structures,
                                        @Param("moi") String moi, Pageable pageable);

    /**
     * Demandes qui attendent un geste de l'utilisateur : les siennes à
     * compléter, celles des autres à traiter, et, pour une étape du circuit,
     * celles où il n'en a franchi aucune.
     */
    @Query("select r from ReallocationEntity r where"
            + " (r.demandeur = :moi and r.etat in :miennes)"
            + " or (r.demandeur <> :moi and (:toutes = true or r.structureSourceId in :structures"
            + " or r.structureCibleId in :structures) and (r.etat in :autres or (r.etat in :circuit and not exists"
            + " (select 1 from EtapeReallocationEntity p where p.reallocationId = r.id and p.cycle = r.cycle"
            + " and p.acteur = :moi and p.action in :franchies))))")
    Page<ReallocationEntity> aTraiter(@Param("moi") String moi, @Param("miennes") Collection<EtatReallocation> miennes,
                                      @Param("autres") Collection<EtatReallocation> autres,
                                      @Param("circuit") Collection<EtatReallocation> circuit,
                                      @Param("franchies") Collection<ActionReallocation> franchies,
                                      @Param("toutes") boolean toutes, @Param("structures") Collection<UUID> structures,
                                      Pageable pageable);

    /** Nombre et montant par niveau et par état : {@code [NiveauReallocation, EtatReallocation, Long, Long]}. */
    @Query("select r.niveau, r.etat, count(r), sum(r.montant) from ReallocationEntity r where r.exerciceId = :exerciceId"
            + " and (:toutes = true or r.structureSourceId in :structures or r.structureCibleId in :structures)"
            + " group by r.niveau, r.etat")
    List<Object[]> synthese(@Param("exerciceId") UUID exerciceId, @Param("toutes") boolean toutes,
                            @Param("structures") Collection<UUID> structures);

    /**
     * Lignes que plus de {@code seuil} réallocations ont touchées, d'après le
     * journal : {@code [ligne, nombre, cédé, reçu]}, les plus modifiées d'abord.
     */
    @Query("select m.ligneId, count(m), sum(case when m.montant < 0 then -m.montant else 0L end),"
            + " sum(case when m.montant > 0 then m.montant else 0L end)"
            + " from MouvementBudgetaireEntity m join LigneBudgetaireEntity l on l.id = m.ligneId"
            + " where m.type = com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeMouvement.REALLOCATION"
            + " and l.exerciceId = :exerciceId and (:toutes = true or l.structureId in :structures)"
            + " group by m.ligneId having count(m) > :seuil order by count(m) desc")
    List<Object[]> lignesTropModifiees(@Param("exerciceId") UUID exerciceId, @Param("seuil") long seuil,
                                       @Param("toutes") boolean toutes, @Param("structures") Collection<UUID> structures);

    /** Demandes dont le comité a dépassé l'échéance sans qu'une relance soit partie. */
    @Query("select r from ReallocationEntity r where r.etat = :etat and r.echeanceAvis < :aujourdhui"
            + " and r.relanceLe is null order by r.echeanceAvis")
    List<ReallocationEntity> aRelancer(@Param("etat") EtatReallocation etat, @Param("aujourdhui") LocalDate aujourdhui);

    /**
     * Lignes de dépense d'un exercice exécutoire dont les codes ou les libellés
     * contiennent la recherche, comme pour l'imputation d'une dépense :
     * {@code [id, référence, libellé, année, disponible, structure]}. Toutes
     * structures : une unité demande souvent le crédit d'une autre.
     */
    @Query(value = "SELECT CAST(l.id AS varchar), e.code || ' × ' || n.code,"
            + " coalesce(u.code || ' — ', '') || e.libelle || ' / ' || n.libelle, x.annee,"
            + " coalesce(q.credit_ouvert - q.mis_de_cote - q.engage, 0), CAST(l.structure_id AS varchar)"
            + " FROM budget_ligne l"
            + " JOIN budget_exercice x ON x.id = l.exercice_id AND x.etat = 'EXECUTOIRE'"
            + " JOIN budget_element_programmatique e ON e.id = l.element_id"
            + " JOIN budget_nature n ON n.id = l.nature_id AND n.sens = 'DEPENSE'"
            + " LEFT JOIN budget_structure s ON s.id = l.structure_id"
            + " LEFT JOIN unites_organisationnelles u ON u.id = s.unite_id"
            + " LEFT JOIN budget_ligne_situation q ON q.ligne_id = l.id"
            + " WHERE (:compacte = ''"
            + " OR strpos(regexp_replace(sodepa_cle(coalesce(u.code, '') || e.code || n.code), '[^a-z0-9]', '', 'g'), :compacte) > 0"
            + " OR strpos(sodepa_cle(e.libelle || ' ' || n.libelle || ' ' || coalesce(u.intitule, '')), :normalisee) > 0)"
            + " ORDER BY x.annee DESC, e.code, n.code, u.code LIMIT :limite", nativeQuery = true)
    List<Object[]> lignesReallouables(@Param("compacte") String compacte, @Param("normalisee") String normalisee,
                                      @Param("limite") int limite);
}
