package com.sodepa.erp.budgetaire.cloture.infrastructure.repo;

import com.sodepa.erp.budgetaire.cloture.infrastructure.entities.EtatReport;
import com.sodepa.erp.budgetaire.cloture.infrastructure.entities.NatureReport;
import com.sodepa.erp.budgetaire.cloture.infrastructure.entities.ReportEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EngagementEntity;
import com.sodepa.erp.budgetaire.visa.infrastructure.entities.VisaBudgetaireEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Accès aux reports et aux restes d'un exercice. */
public interface ReportRepository extends JpaRepository<ReportEntity, UUID> {

    List<ReportEntity> findByExerciceIdOrderByProposeLe(UUID exerciceId);

    boolean existsByEngagementIdAndNatureAndEtatNot(UUID engagementId, NatureReport nature, EtatReport etat);

    boolean existsByEngagementIdAndNatureAndEtat(UUID engagementId, NatureReport nature, EtatReport etat);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ReportEntity r where r.id = :id")
    Optional<ReportEntity> verrouiller(@Param("id") UUID id);

    @Query("select v from VisaBudgetaireEntity v where v.exerciceId = :exerciceId"
            + " and v.etat = com.sodepa.erp.budgetaire.visa.infrastructure.entities.EtatVisa.VISE order by v.numero")
    List<VisaBudgetaireEntity> misesDeCote(@Param("exerciceId") UUID exerciceId);

    /** Bons qui gardent un reste à liquider ou à payer. */
    @Query("select e from EngagementEntity e where e.exerciceId = :exerciceId"
            + " and e.etat <> com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatEngagement.ANNULE"
            + " and e.montant - e.montantDesengage > e.montantPaye order by e.numero")
    List<EngagementEntity> bonsNonSoldes(@Param("exerciceId") UUID exerciceId);

    /** Disponible des lignes de dépense : ce que la clôture annule. */
    @Query("select coalesce(sum(s.creditOuvert - s.misDeCote - s.engage), 0L) from SituationLigneEntity s"
            + " join LigneBudgetaireEntity l on l.id = s.ligneId join NatureBudgetaireEntity n on n.id = l.natureId"
            + " where l.exerciceId = :exerciceId and s.creditOuvert - s.misDeCote - s.engage > 0"
            + " and n.sens = com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire.DEPENSE")
    long creditsNonConsommes(@Param("exerciceId") UUID exerciceId);

    /** Ligne d'un autre exercice qui a les mêmes structure, élément et nature. */
    @Query("select c.id from LigneBudgetaireEntity l join LigneBudgetaireEntity c on c.structureId = l.structureId"
            + " and c.elementId = l.elementId and c.natureId = l.natureId"
            + " where l.id = :ligneId and c.exerciceId = :exerciceId")
    Optional<UUID> correspondante(@Param("ligneId") UUID ligneId, @Param("exerciceId") UUID exerciceId);

    /** Le bon de commande suit le bon d'engagement qui le couvre désormais. */
    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE budget_bon_commande SET engagement_id = :nouveau, version = version + 1"
            + " WHERE engagement_id = :ancien", nativeQuery = true)
    void rattacherCommande(@Param("ancien") UUID ancien, @Param("nouveau") UUID nouveau);
}
