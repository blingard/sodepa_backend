package com.sodepa.erp.budgetaire.engagement.infrastructure.repo;

import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtapeSignature;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatEngagement;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EngagementRepository extends JpaRepository<EngagementEntity, UUID> {

    /** Le bon, verrouillé : deux liquidations ou deux signatures simultanées passent l'une après l'autre. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from EngagementEntity e where e.id = :id")
    Optional<EngagementEntity> verrouiller(@Param("id") UUID id);

    /** L'identifiant seul : lire le bon avant {@link #verrouiller} en garderait une version périmée. */
    @Query("select e.id from EngagementEntity e where e.numero = :numero")
    Optional<UUID> identifiantDe(@Param("numero") String numero);

    /** Bons d'un dossier d'un autre module, hors annulés. */
    List<EngagementEntity> findByDossierModuleAndDossierIdAndEtatNot(String module, UUID dossierId,
                                                                    EtatEngagement etat);

    /** Bons en vigueur de la même pièce et du même montant : une saisie faite deux fois. */
    @Query("select e from EngagementEntity e where e.exerciceId = :exercice and e.structureId = :structure"
            + " and e.typeDepense = :type and lower(e.referencePiece) = lower(:reference) and e.montant = :montant"
            + " and e.etat <> EtatEngagement.ANNULE order by e.etabliLe")
    List<EngagementEntity> dejaEngages(@Param("exercice") UUID exerciceId, @Param("structure") UUID structureId,
                                       @Param("type") TypeDepense type, @Param("reference") String reference,
                                       @Param("montant") long montant);

    List<EngagementEntity> findByExerciceIdAndTypeDepenseAndEtatNot(UUID exerciceId, TypeDepense typeDepense,
                                                                    EtatEngagement etat);

    List<EngagementEntity> findByExerciceIdAndTypeDepenseAndPeriodeAndEtatNot(UUID exerciceId, TypeDepense typeDepense,
                                                                              String periode, EtatEngagement etat);

    List<EngagementEntity> findByTypeDepenseAndEtatNot(TypeDepense typeDepense, EtatEngagement etat);

    List<EngagementEntity> findByEngagementInitialId(UUID engagementInitialId);

    /** Bons du périmètre ; un filtre nul ne restreint rien, « % » accepte tout texte. */
    @Query("select e from EngagementEntity e where (:exercice is null or e.exerciceId = :exercice)"
            + " and (:structure is null or e.structureId = :structure)"
            + " and (:type is null or e.typeDepense = :type) and e.etat in :etats"
            + " and (lower(e.numero) like :texte or lower(e.objet) like :texte or lower(e.beneficiaire) like :texte"
            + " or lower(e.referencePiece) like :texte)"
            + " and (:toutes = true or e.structureId in :structures)")
    Page<EngagementEntity> rechercher(@Param("exercice") UUID exerciceId, @Param("structure") UUID structureId,
                                      @Param("type") TypeDepense type, @Param("etats") Collection<EtatEngagement> etats,
                                      @Param("texte") String texte, @Param("toutes") boolean toutes,
                                      @Param("structures") Collection<UUID> structures, Pageable pageable);

    /** Bons qui attendent l'une de ces étapes, les plus anciens d'abord. */
    @Query("select e from EngagementEntity e where e.etat = EtatEngagement.EN_SIGNATURE and e.etape in :etapes"
            + " and e.etabliPar <> :acteur"
            + " and not exists (select s from SignatureEngagementEntity s where s.engagementId = e.id"
            + " and s.cycle = e.cycle and s.acteur = :acteur)"
            + " and (:toutes = true or e.structureId in :structures) order by e.etabliLe")
    List<EngagementEntity> aDecider(@Param("etapes") Collection<EtapeSignature> etapes, @Param("acteur") String acteur,
                                    @Param("toutes") boolean toutes, @Param("structures") Collection<UUID> structures);
}
