package com.sodepa.erp.budgetaire.rapport.infrastructure.repo;

import com.sodepa.erp.budgetaire.alerte.infrastructure.entities.AlerteEntity;
import com.sodepa.erp.budgetaire.rapport.infrastructure.entities.RapportEntity;
import com.sodepa.erp.budgetaire.rapport.infrastructure.entities.TypeRapport;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.ReallocationEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Accès aux rapports. */
public interface RapportRepository extends JpaRepository<RapportEntity, UUID> {

    /** Le rapport d'une période ; {@code structureId} nul pour toute la SODEPA. */
    @Query("select r from RapportEntity r where r.type = :type and r.exerciceId = :exerciceId and r.periode = :periode"
            + " and (r.structureId = :structureId or (:structureId is null and r.structureId is null))")
    Optional<RapportEntity> trouver(@Param("type") TypeRapport type, @Param("exerciceId") UUID exerciceId,
                                    @Param("periode") Integer periode, @Param("structureId") UUID structureId);

    List<RapportEntity> findByTypeAndExerciceIdAndPeriode(TypeRapport type, UUID exerciceId, Integer periode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RapportEntity r where r.id = :id")
    Optional<RapportEntity> verrouiller(@Param("id") UUID id);

    /** Un rapport de toute la SODEPA ne se voit qu'avec la vue globale. */
    @Query("select r from RapportEntity r where r.type in :types and (:exerciceId is null or r.exerciceId = :exerciceId)"
            + " and (:periode is null or r.periode = :periode)"
            + " and (:structureId is null or r.structureId = :structureId)"
            + " and (:toutes = true or r.structureId in :structures)")
    Page<RapportEntity> rechercher(@Param("types") Collection<TypeRapport> types, @Param("exerciceId") UUID exerciceId,
                                   @Param("periode") Integer periode, @Param("structureId") UUID structureId,
                                   @Param("toutes") boolean toutes, @Param("structures") Collection<UUID> structures,
                                   Pageable pageable);

    /** Rapports à rappeler : pas remis, échéance atteinte à {@code jour}, aucun rappel envoyé. */
    @Query("select r from RapportEntity r where r.etat = com.sodepa.erp.budgetaire.rapport.infrastructure.entities"
            + ".EtatRapport.GENERE and r.rappelLe is null and r.echeance <= :jour")
    List<RapportEntity> aRappeler(@Param("jour") LocalDate jour);

    /** Structures qui ont des lignes dans l'exercice. */
    @Query("select distinct l.structureId from LigneBudgetaireEntity l where l.exerciceId = :exerciceId")
    List<UUID> structuresBudgetees(@Param("exerciceId") UUID exerciceId);

    /**
     * Nombre d'engagements, de liquidations et de paiements d'un exercice, par
     * structure : {@code [structure, type, depuis début, en tout]}.
     */
    @Query("select l.structureId, o.type, count(distinct case when o.dateOperation >= :debut then o.id end),"
            + " count(distinct o.id) from MouvementBudgetaireEntity m"
            + " join OperationBudgetaireEntity o on o.id = m.operationId"
            + " join LigneBudgetaireEntity l on l.id = m.ligneId"
            + " where o.exerciceId = :exerciceId and o.dateOperation <= :fin and o.type in ("
            + "com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeOperation.ENGAGEMENT, "
            + "com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeOperation.LIQUIDATION, "
            + "com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeOperation.PAIEMENT)"
            + " group by l.structureId, o.type")
    List<Object[]> nombres(@Param("exerciceId") UUID exerciceId, @Param("debut") LocalDate debut,
                           @Param("fin") LocalDate fin);

    /** Réallocations exécutées dans l'intervalle. */
    @Query("select r from ReallocationEntity r where r.exerciceId = :exerciceId and r.executeeLe >= :debut"
            + " and r.executeeLe < :fin order by r.executeeLe")
    List<ReallocationEntity> reallocations(@Param("exerciceId") UUID exerciceId, @Param("debut") Instant debut,
                                           @Param("fin") Instant fin);

    /** Alertes de consommation parties dans l'intervalle. */
    @Query("select a from AlerteEntity a join LigneBudgetaireEntity l on l.id = a.ligneId"
            + " where l.exerciceId = :exerciceId and a.signaleeLe >= :debut and a.signaleeLe < :fin"
            + " order by a.signaleeLe")
    List<AlerteEntity> alertes(@Param("exerciceId") UUID exerciceId, @Param("debut") Instant debut,
                               @Param("fin") Instant fin);
}
