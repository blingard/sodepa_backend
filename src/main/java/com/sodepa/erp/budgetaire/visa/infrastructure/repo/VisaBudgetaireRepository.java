package com.sodepa.erp.budgetaire.visa.infrastructure.repo;

import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.visa.infrastructure.entities.EtatVisa;
import com.sodepa.erp.budgetaire.visa.infrastructure.entities.VisaBudgetaireEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VisaBudgetaireRepository extends JpaRepository<VisaBudgetaireEntity, UUID> {

    /** Demande encore utile pour une pièce d'un autre module : ni refusée, ni libérée, ni abandonnée. */
    Optional<VisaBudgetaireEntity> findFirstByModuleOrigineAndPieceIdAndEtatIn(String module, UUID pieceId,
                                                                             Collection<EtatVisa> etats);

    /** Demandes en cours pour la même pièce, quel que soit le module qui l'a présentée. */
    @Query("select v from VisaBudgetaireEntity v where v.exerciceId = :exercice and v.structureId = :structure"
            + " and v.typeDepense = :type and lower(v.referencePiece) = lower(:reference) and v.etat in :etats"
            + " order by v.demandeLe")
    List<VisaBudgetaireEntity> enCoursPour(@Param("exercice") UUID exerciceId, @Param("structure") UUID structureId,
                                           @Param("type") TypeDepense type, @Param("reference") String reference,
                                           @Param("etats") Collection<EtatVisa> etats);

    /**
     * Visas du périmètre, les plus anciens d'abord quand on cherche les mises de
     * côté à relancer, les plus récents sinon ({@code tri} de la page).
     *
     * @param avantLe visas accordés avant cet instant ; une date lointaine n'exclut rien
     * @param texte   motif {@code like} ; « % » n'exclut rien
     */
    @Query("select v from VisaBudgetaireEntity v where (:exercice is null or v.exerciceId = :exercice)"
            + " and (:structure is null or v.structureId = :structure)"
            + " and (:type is null or v.typeDepense = :type) and v.etat in :etats"
            + " and (v.viseLe is null or v.viseLe < :avantLe)"
            + " and (lower(v.objet) like :texte or lower(v.numero) like :texte"
            + " or lower(v.referencePiece) like :texte)"
            + " and (:toutes = true or v.structureId in :structures)")
    Page<VisaBudgetaireEntity> rechercher(@Param("exercice") UUID exerciceId, @Param("structure") UUID structureId,
                                          @Param("type") TypeDepense type, @Param("etats") Collection<EtatVisa> etats,
                                          @Param("avantLe") Instant avantLe, @Param("texte") String texte,
                                          @Param("toutes") boolean toutes,
                                          @Param("structures") Collection<UUID> structures, Pageable pageable);
}
