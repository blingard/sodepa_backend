package com.sodepa.erp.budgetaire.liquidation.infrastructure.adapter;

import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import com.sodepa.erp.budgetaire.engagement.application.EngagementSigne;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.EngagementRepository;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.entities.LiquidationEntity;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.entities.TypeLiquidation;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.repo.LiquidationRepository;
import com.sodepa.erp.budgetaire.parametre.application.ParametresEnVigueur;
import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.CodeParametre;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Ce que la signature d'un bon rend dû aussitôt : l'avance d'une mission, la
 * paie du mois, le solde d'une facture que le bon complète. Dans la transaction de la
 * signature : l'un ne va pas sans l'autre.
 */
@Component
@RequiredArgsConstructor
public class SuitesDeSignature {

    private final EngagementRepository engagementRepository;
    private final LiquidationRepository liquidationRepository;
    private final PrononceLiquidation prononce;
    private final ParametresEnVigueur parametres;

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void bonSigne(EngagementSigne signature) {
        EngagementEntity be = engagementRepository.findById(signature.engagementId()).orElseThrow();
        if (be.getEngagementInitialId() != null) {
            solderLaFacture(be);
        } else if (be.getTypeDepense() == TypeDepense.MISSION) {
            avancer(be, signature.signeLe());
        } else if (be.getTypeDepense() == TypeDepense.PAIE) {
            // Le DG signe le bon avec les titres de paiement : tout est dû (US-BUD-221).
            liquider(be, TypeLiquidation.PAIE, be.getReferencePiece(), be.getMontant());
        }
    }

    /** Avance de 65 % ; le solde attend les pièces justificatives (US-BUD-217, RG-BUD-037). */
    private void avancer(EngagementEntity be, LocalDate date) {
        long avance = BigDecimal.valueOf(be.getMontant())
                .multiply(parametres.valeur(CodeParametre.AVANCE_MISSION_TAUX, date))
                .divide(BigDecimal.valueOf(100), RoundingMode.DOWN).longValue();
        if (avance > 0) {
            liquider(be, TypeLiquidation.AVANCE, be.getReferencePiece(), avance);
        }
    }

    private void solderLaFacture(EngagementEntity complement) {
        for (LiquidationEntity facture : liquidationRepository
                .findByComplementIdAndMontantEnAttenteGreaterThan(complement.getId(), 0)) {
            liquider(complement, TypeLiquidation.COMPLEMENT, facture.getReferenceFacture(),
                    facture.getMontantEnAttente());
            facture.setMontantEnAttente(0L);
            liquidationRepository.saveAndFlush(facture);
        }
    }

    private void liquider(EngagementEntity be, TypeLiquidation type, String reference, long montant) {
        Map<UUID, Long> restes = be.getImputations().stream()
                .collect(Collectors.toMap(ImputationLigne::ligneId, ImputationLigne::montant));
        prononce.prononcer(LiquidationEntity.builder().id(UUID.randomUUID()).engagementId(be.getId()).type(type)
                        .referenceFacture(reference).montantFacture(montant).montant(0L).montantEnAttente(0L).build(),
                be, ImputationLigne.repartir(montant, be.getImputations(), restes));
    }
}
