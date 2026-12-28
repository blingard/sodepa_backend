package com.sodepa.erp.budgetaire.liquidation.infrastructure.adapter;

import com.sodepa.erp.budgetaire.anomalie.infrastructure.adapter.AnomalieAdapter;
import com.sodepa.erp.budgetaire.anomalie.infrastructure.entities.TypeAnomalie;
import com.sodepa.erp.budgetaire.commun.ActionApresValidation;
import com.sodepa.erp.budgetaire.depense.application.MessageBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.DestinatairesBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.CircuitSignature;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.EngagementRepository;
import com.sodepa.erp.budgetaire.liquidation.application.FactureRecue;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.entities.EtatLiquidation;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.entities.LiquidationEntity;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.entities.TypeLiquidation;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.repo.LiquidationRepository;
import com.sodepa.erp.share.UtilsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Clock;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.fcfa;

/** Propose à l'ordonnateur la liquidation d'une facture reçue par un autre module (US-BUD-242). */
@Component
@RequiredArgsConstructor
@Slf4j
public class PropositionLiquidation {

    private final LiquidationRepository liquidationRepository;
    private final EngagementRepository engagementRepository;
    private final AnomalieAdapter anomalies;
    private final LignesDepense lignes;
    private final DestinatairesBudget destinataires;
    private final UtilsService utilsService;
    private final ApplicationEventPublisher evenements;
    private final ActionApresValidation apresValidation;
    private final Clock horloge;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void factureRecue(FactureRecue facture) {
        apresValidation.executer("liquidation de la facture " + facture.reference(), () -> proposer(facture),
                () -> signaler(facture, "n'a pas pu être proposée à la liquidation"));
    }

    @Transactional
    public void proposer(FactureRecue facture) {
        Optional<EngagementEntity> couvre = engagementRepository.findByDossierModuleAndDossierIdAndEtatNot(
                        facture.module(), facture.dossierId(), EtatEngagement.ANNULE).stream()
                .filter(b -> b.getEtat().liquidable()).findFirst();
        if (couvre.isEmpty()) {
            signaler(facture, "n'est couverte par aucun bon d'engagement signé");
            return;
        }
        EngagementEntity be = couvre.get();
        if (liquidationRepository.existsByEngagementIdAndReferenceFactureIgnoreCase(be.getId(), facture.reference())) {
            return;
        }
        liquidationRepository.saveAndFlush(LiquidationEntity.builder().id(UUID.randomUUID()).engagementId(be.getId())
                .type(TypeLiquidation.FACTURE).etat(EtatLiquidation.PROPOSEE).referenceFacture(facture.reference())
                .dateFacture(facture.date()).montantFacture(facture.montant()).montant(0L).montantEnAttente(0L)
                .proposePar(utilsService.getCurrentUserData().userId()).proposeLe(horloge.instant()).build());
        Set<UUID> ordonnateur = be.getCircuit() == CircuitSignature.UNITE
                ? destinataires.ordonnateur(lignes.structure(be.getStructureId()))
                : destinataires.postes(DestinatairesBudget.POSTE_DG);
        if (!ordonnateur.isEmpty()) {
            evenements.publishEvent(new MessageBudget(ordonnateur, "Facture à liquider", "Facture " + facture.reference()
                    + " de " + fcfa(facture.montant()) + ", dossier " + facture.dossierReference() + ", bon "
                    + be.getNumero() + "."));
        }
        log.info("Facture {} proposée à la liquidation du bon {}.", facture.reference(), be.getNumero());
    }

    private void signaler(FactureRecue f, String quoi) {
        anomalies.signaler(TypeAnomalie.ACHAT_NON_SUIVI, f.module() + ":" + f.dossierReference() + ":" + f.reference(),
                "La facture " + f.reference() + " du dossier " + f.dossierReference() + " " + quoi + ".");
    }
}
