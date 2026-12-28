package com.sodepa.erp.budgetaire.engagement.infrastructure.adapter;

import com.sodepa.erp.budgetaire.depense.application.MessageBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.DestinatairesBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import com.sodepa.erp.budgetaire.engagement.application.EngagementsDesModules.EngagementAnnule;
import com.sodepa.erp.budgetaire.engagement.application.inputs.MotifEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.ReduireEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.BonCommandeEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatBonCommande;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.BonCommandeRepository;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.EngagementRepository;
import com.sodepa.erp.budgetaire.execution.application.inputs.DesengagementInput;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.DemandeOperation;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.MoteurExecution;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.fcfa;
import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/**
 * Annulation et réduction d'un bon d'engagement (US-BUD-213, F-BUD-016).
 *
 * <p>
 * Le crédit revient par un mouvement de désengagement ; le bon et son
 * historique restent consultables. Ce qui est liquidé est dû : cela ne s'annule
 * plus.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AnnulationEngagementAdapter {

    private final EngagementRepository engagementRepository;
    private final BonCommandeRepository bonCommandeRepository;
    private final DossierEngagement dossiers;
    private final MoteurExecution moteur;
    private final UtilsService utilsService;
    private final ApplicationEventPublisher evenements;
    private final Clock horloge;

    @Transactional
    public EngagementDetailOutput annuler(MotifEngagementInput input) {
        utilsService.hasPermission(Permissions.ANNULER_BUDGET_ENGAGEMENT);

        String motif = motif(input.motif());
        EngagementEntity be = dossiers.aModifier(input.engagementId());
        if (be.getMontantLiquide() > 0) {
            throw new ConflitMetierException("ENGAGEMENT_LIQUIDE", "Le bon " + be.getNumero() + " est liquidé pour "
                    + fcfa(be.getMontantLiquide()) + " : il ne s'annule plus. Réduisez son reliquat s'il en reste.");
        }
        if (be.getEtat() == EtatEngagement.ANNULE) {
            throw DossierEngagement.refusEtat(be, "est déjà annulé");
        }
        exigerSecondePersonne(be);
        restituer(be, motif);
        bonCommandeRepository.findByEngagementId(be.getId()).ifPresent(c -> annuler(c, motif));
        return dossiers.detail(be);
    }

    /** Rend une part du crédit d'un bon signé, qui garde le reste. */
    @Transactional
    public EngagementDetailOutput reduire(ReduireEngagementInput input) {
        utilsService.hasPermission(Permissions.ANNULER_BUDGET_ENGAGEMENT);

        String motif = motif(input.motif());
        EngagementEntity be = dossiers.aModifier(input.engagementId());
        if (!be.getEtat().liquidable()) {
            throw DossierEngagement.refusEtat(be, be.getEtat() == EtatEngagement.ETABLI
                    || be.getEtat() == EtatEngagement.EN_SIGNATURE
                    ? "n'est pas signé : annulez-le et établissez-en un autre" : "n'a plus de reliquat à rendre");
        }
        exigerSecondePersonne(be);
        if (input.imputations() == null || input.imputations().isEmpty()) {
            throw new RequeteInvalideException("IMPUTATION_OBLIGATOIRE", "Indiquez le montant à rendre, ligne par ligne.");
        }
        long rendu = ImputationLigne.total(input.imputations());
        if (be.getMontantLiquide() == 0 && rendu >= be.resteALiquider()) {
            throw new ConflitMetierException("REDUCTION_TOTALE",
                    "Rendre tout le montant, c'est annuler le bon : utilisez l'annulation.");
        }
        desengager(be, "REDUCTION:" + be.getId() + ":" + be.getMontantDesengage(), input.imputations());
        be.setMotifAnnulation(motif);
        be.suivreSesMontants();
        engagementRepository.saveAndFlush(be);
        informer(be, "Bon d'engagement réduit", fcfa(rendu) + " rendus. " + motif);
        return dossiers.detail(be);
    }

    /** Rend tout le reliquat : un bon jamais liquidé est annulé, un autre s'arrête à ce qui est liquidé. */
    void restituer(EngagementEntity be, String motif) {
        long reste = solder(be, "ANNULATION:" + be.getId(), motif);
        if (be.getEtat() == EtatEngagement.ANNULE && be.getDossierId() != null) {
            evenements.publishEvent(new EngagementAnnule(be.getDossierModule(), be.getDossierId(), be.getId(),
                    be.getNumero()));
        }
        informer(be, "Bon d'engagement annulé", fcfa(reste) + " rendus. " + motif);
        log.info("Bon {} : {} FCFA désengagés.", be.getNumero(), reste);
    }

    /**
     * Rend le reliquat qu'un bon de l'exercice suivant reprend (US-BUD-408). Le
     * module d'origine n'en sait rien : pour lui, la commande continue.
     */
    public void solderPourReport(EngagementEntity be, String motif) {
        solder(be, "REPORT:" + be.getId(), motif);
    }

    private long solder(EngagementEntity be, String cle, String motif) {
        long reste = be.resteALiquider();
        desengager(be, cle, moteur.resteALiquider(be.cle()).entrySet().stream()
                .map(e -> new ImputationLigne(e.getKey(), e.getValue())).toList());
        be.setMotifAnnulation(motif);
        if (be.getMontantLiquide() == 0) {
            be.setEtat(EtatEngagement.ANNULE);
            be.setEtape(null);
            be.setAnnulePar(utilsService.getCurrentUserData().userId());
            be.setAnnuleLe(horloge.instant());
        } else {
            be.suivreSesMontants();
        }
        engagementRepository.saveAndFlush(be);
        return reste;
    }

    void annuler(BonCommandeEntity commande, String motif) {
        commande.setEtat(EtatBonCommande.ANNULE);
        commande.setAnnuleLe(LocalDate.now(horloge));
        commande.setAnnulePar(utilsService.getCurrentUserData().userId());
        commande.setMotif(motif);
        bonCommandeRepository.saveAndFlush(commande);
    }

    private void desengager(EngagementEntity be, String cle, List<ImputationLigne> imputations) {
        moteur.executer(DemandeOperation.desengagement(new DesengagementInput(cle, EtablissementEngagement.piece(be),
                null, be.cle(), ImputationLigne.pourLeJournal(imputations)))).exigerAcceptee();
        be.setMontantDesengage(be.getMontantDesengage() + ImputationLigne.total(imputations));
    }

    /** Un bon signé engage la SODEPA : son auteur ne le défait pas seul (F-BUD-016, RG-BUD-021). */
    private void exigerSecondePersonne(EngagementEntity be) {
        if (be.getSigneLe() != null && utilsService.getCurrentUserData().userId().equals(be.getEtabliPar())) {
            throw new ConflitMetierException("ANNULATION_PAR_SON_AUTEUR", "Vous avez établi le bon " + be.getNumero()
                    + ", signé depuis : une autre personne l'annule ou le réduit.");
        }
    }

    private void informer(EngagementEntity be, String titre, String suite) {
        Set<UUID> auteur = DestinatairesBudget.compte(be.getEtabliPar());
        if (!auteur.isEmpty()) {
            evenements.publishEvent(new MessageBudget(auteur, titre, be.getNumero() + " — " + be.getObjet() + " : "
                    + suite));
        }
    }

    private static String motif(String motif) {
        return texte(motif, 1000, "MOTIF_OBLIGATOIRE", "Indiquez le motif.");
    }
}
