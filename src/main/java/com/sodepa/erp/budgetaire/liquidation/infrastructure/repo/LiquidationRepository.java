package com.sodepa.erp.budgetaire.liquidation.infrastructure.repo;

import com.sodepa.erp.budgetaire.liquidation.infrastructure.entities.EtatLiquidation;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.entities.LiquidationEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LiquidationRepository extends JpaRepository<LiquidationEntity, UUID> {

    List<LiquidationEntity> findByEngagementId(UUID engagementId);

    /** Factures dont le solde attend la signature de ce bon complémentaire. */
    List<LiquidationEntity> findByComplementIdAndMontantEnAttenteGreaterThan(UUID complementId, long montant);

    boolean existsByEngagementIdAndReferenceFactureIgnoreCase(UUID engagementId, String referenceFacture);

    Optional<LiquidationEntity> findByNumero(String numero);

    List<LiquidationEntity> findByReferenceFactureIgnoreCaseAndEtat(String referenceFacture, EtatLiquidation etat);

    boolean existsByEngagementIdAndReferenceFactureIgnoreCaseAndEtat(UUID engagementId, String referenceFacture,
                                                                     EtatLiquidation etat);

    /**
     * Liquidations du périmètre.
     *
     * @param aPayer    ne garde que celles dont le bon n'est pas entièrement payé
     * @param enAttente ne garde que les factures dont l'écart attend un complément
     */
    @Query("select l from LiquidationEntity l, EngagementEntity e where e.id = l.engagementId and l.etat in :etats"
            + " and (:engagement is null or e.id = :engagement)"
            + " and (:aPayer = false or e.montantLiquide > e.montantPaye)"
            + " and (:enAttente = false or l.montantEnAttente > 0)"
            + " and (lower(l.referenceFacture) like :texte or lower(e.numero) like :texte"
            + " or lower(e.beneficiaire) like :texte)"
            + " and (:toutes = true or e.structureId in :structures)")
    Page<LiquidationEntity> rechercher(@Param("etats") Collection<EtatLiquidation> etats,
                                       @Param("engagement") UUID engagementId, @Param("aPayer") boolean aPayer,
                                       @Param("enAttente") boolean enAttente, @Param("texte") String texte,
                                       @Param("toutes") boolean toutes,
                                       @Param("structures") Collection<UUID> structures, Pageable pageable);
}
