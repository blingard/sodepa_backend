package com.sodepa.erp.budgetaire.liquidation.infrastructure.adapter;

import com.sodepa.erp.budgetaire.depense.application.MessageBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.DestinatairesBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.NumerosDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.NumerosDepense.Prefixe;
import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.GenerationBonCommande;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.EngagementRepository;
import com.sodepa.erp.budgetaire.execution.application.inputs.LiquidationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PaiementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PieceOrigine;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.DemandeOperation;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.MoteurExecution;
import com.sodepa.erp.budgetaire.liquidation.application.LiquidationPrononcee;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.entities.EtatLiquidation;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.entities.LiquidationEntity;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.entities.TypeLiquidation;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.repo.LiquidationRepository;
import com.sodepa.erp.share.UtilsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.fcfa;

/**
 * Écrit une liquidation et son mouvement, dans la transaction de l'appelant.
 *
 * <p>
 * Sert à la facture que l'ordonnateur liquide, à l'avance d'une mission et au
 * solde d'une facture complétée. Aucune habilitation n'est contrôlée ici.
 * </p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PrononceLiquidation {

    private final LiquidationRepository liquidationRepository;
    private final EngagementRepository engagementRepository;
    private final GenerationBonCommande bonsCommande;
    private final MoteurExecution moteur;
    private final NumerosDepense numeros;
    private final LignesDepense lignes;
    private final DestinatairesBudget destinataires;
    private final UtilsService utilsService;
    private final ApplicationEventPublisher evenements;
    private final Clock horloge;

    /**
     * Liquide {@code imputations} sur le bon, déjà verrouillé.
     *
     * @param liquidation facture, déjà renseignée ; son montant liquidé et son numéro sont posés ici
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public LiquidationEntity prononcer(LiquidationEntity liquidation, EngagementEntity be,
                                       List<ImputationLigne> imputations) {
        long montant = ImputationLigne.total(imputations);
        numeroter(liquidation, be, imputations);
        moteur.executer(DemandeOperation.liquidation(new LiquidationInput(cle(liquidation), piece(liquidation), null,
                be.cle(), ImputationLigne.pourLeJournal(imputations), liquidation.isDefinitive()))).exigerAcceptee();
        be.setMontantLiquide(be.getMontantLiquide() + montant);
        if (liquidation.isDefinitive()) {
            be.setMontantDesengage(be.getMontantDesengage() + be.resteALiquider());
        }
        be.suivreSesMontants();
        engagementRepository.saveAndFlush(be);
        if (liquidation.getType() == TypeLiquidation.FACTURE) {
            bonsCommande.executer(be.getId());
        }
        transmettre(liquidation, be);
        return liquidation;
    }

    /**
     * Impute les dépenses réelles de la caisse B : la ligne de caisse est
     * désengagée d'autant, les lignes réelles portent la dépense, déjà payée.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public LiquidationEntity justifier(LiquidationEntity liquidation, EngagementEntity be,
                                       List<ImputationLigne> depenses) {
        long montant = ImputationLigne.total(depenses);
        numeroter(liquidation, be, depenses);
        moteur.executer(DemandeOperation.justification(new PaiementInput(cle(liquidation), piece(liquidation), null,
                be.cle(), ImputationLigne.pourLeJournal(depenses)))).exigerAcceptee();
        be.setMontantLiquide(be.getMontantLiquide() + montant);
        be.setMontantPaye(be.getMontantPaye() + montant);
        be.suivreSesMontants();
        engagementRepository.saveAndFlush(be);
        annoncer(liquidation, be);
        return liquidation;
    }

    private static String cle(LiquidationEntity liquidation) {
        return "LIQ:" + liquidation.getId();
    }

    private static PieceOrigine piece(LiquidationEntity liquidation) {
        return new PieceOrigine("BUDGET", "LIQUIDATION", liquidation.getNumero());
    }

    private void numeroter(LiquidationEntity liquidation, EngagementEntity be, List<ImputationLigne> imputations) {
        liquidation.setNumero(numeros.suivant(Prefixe.LIQ, lignes.exercice(be.getExerciceId()), be.getStructureId()));
        liquidation.setMontant(ImputationLigne.total(imputations));
        liquidation.setImputations(new ArrayList<>(imputations));
        liquidation.setEtat(EtatLiquidation.PRONONCEE);
        liquidation.setPrononcePar(utilsService.getCurrentUserData().userId());
        liquidation.setPrononceLe(horloge.instant());
        liquidationRepository.saveAndFlush(liquidation);
    }

    /** La Comptabilité et la Trésorerie prennent la suite (US-BUD-214). */
    private void transmettre(LiquidationEntity liquidation, EngagementEntity be) {
        Set<UUID> suite = destinataires.postes(DestinatairesBudget.POSTE_CHEF_COMPTABLE,
                DestinatairesBudget.POSTE_CHEF_FINANCIER);
        // La paie du mois s'annonce une fois, quand tous ses bons sont signés.
        if (!suite.isEmpty() && liquidation.getType() != TypeLiquidation.PAIE) {
            evenements.publishEvent(new MessageBudget(suite, "Dépense à payer", liquidation.getNumero() + " — "
                    + liquidation.getType().libelle() + " " + liquidation.getReferenceFacture() + " du bon "
                    + be.getNumero() + " : " + fcfa(liquidation.getMontant()) + " dus à " + be.getBeneficiaire() + "."));
        }
        annoncer(liquidation, be);
    }

    private void annoncer(LiquidationEntity liquidation, EngagementEntity be) {
        evenements.publishEvent(new LiquidationPrononcee(liquidation.getId(), liquidation.getNumero(), be.getId(),
                be.getNumero(), be.getDossierModule(), be.getDossierId(), liquidation.getReferenceFacture(),
                liquidation.getMontant()));
        log.info("Liquidation {} : {} FCFA sur le bon {}.", liquidation.getNumero(), liquidation.getMontant(),
                be.getNumero());
    }
}
