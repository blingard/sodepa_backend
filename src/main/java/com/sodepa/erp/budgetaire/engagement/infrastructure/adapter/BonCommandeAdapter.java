package com.sodepa.erp.budgetaire.engagement.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.perimetre.Perimetre;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.engagement.application.inputs.ListerBonsCommandeInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.MotifEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.BonCommandeOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.BonCommandeEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatBonCommande;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.BonCommandeRepository;
import com.sodepa.erp.budgetaire.parametre.application.ParametresEnVigueur;
import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.CodeParametre;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/**
 * Suivi des bons de commande par le Service des Marchés (US-BUD-211,
 * US-BUD-213, RG-BUD-036).
 *
 * <p>
 * Un bon non livré dans son délai se met en demeure, puis s'annule ; son bon
 * d'engagement est alors désengagé. L'annulation reste un acte du service :
 * une tâche automatique défait une commande dont la livraison attend encore
 * d'être saisie.
 * </p>
 */
@Service
@RequiredArgsConstructor
public class BonCommandeAdapter {

    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final BonCommandeRepository bonCommandeRepository;
    private final AnnulationEngagementAdapter annulation;
    private final DossierEngagement dossiers;
    private final ParametresEnVigueur parametres;
    private final PerimetreBudgetaire perimetre;
    private final UtilsService utilsService;
    private final Clock horloge;

    @Transactional(readOnly = true)
    public PageRecord<BonCommandeOutput> lister(ListerBonsCommandeInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_ENGAGEMENT_INFO);

        Perimetre portee = perimetre.courant();
        Page<BonCommandeEntity> page = bonCommandeRepository.rechercher(
                input.etat() == null ? EnumSet.allOf(EtatBonCommande.class) : EnumSet.of(input.etat()),
                portee.toutes(), portee.pourRequete(),
                CircuitReferentielBudgetaire.page(input.pageable(), Sort.by("echeance", "numero")));
        Map<UUID, BonCommandeOutput> parId = dossiers.commandes(page.getContent()).stream()
                .collect(Collectors.toMap(BonCommandeOutput::id, Function.identity()));
        return CircuitReferentielBudgetaire.versPageRecord(page.map(c -> parId.get(c.getId())));
    }

    /** Met le fournisseur en demeure ; le délai de quinze jours court à partir d'aujourd'hui. */
    @Transactional
    public BonCommandeOutput mettreEnDemeure(UUID commandeId) {
        utilsService.hasPermission(Permissions.GERER_BUDGET_BON_COMMANDE);

        BonCommandeEntity commande = accessible(commandeId);
        LocalDate aujourdhui = LocalDate.now(horloge);
        if (!commande.enRetard(aujourdhui)) {
            throw new ConflitMetierException("BON_COMMANDE_DANS_LES_DELAIS", commande.getEtat() == EtatBonCommande.TRANSMIS
                    ? "Le bon " + commande.getNumero() + " s'exécute jusqu'au " + JOUR.format(commande.getEcheance())
                    + " : la mise en demeure vient après."
                    : "Le bon " + commande.getNumero() + " n'est plus en cours d'exécution.");
        }
        int jours = parametres.valeur(CodeParametre.BON_COMMANDE_DELAI_MISE_EN_DEMEURE, aujourdhui).intValue();
        commande.setEtat(EtatBonCommande.EN_DEMEURE);
        commande.setMiseEnDemeureLe(aujourdhui);
        commande.setEcheanceDemeure(aujourdhui.plusDays(jours));
        return dossiers.commandes(List.of(bonCommandeRepository.saveAndFlush(commande))).getFirst();
    }

    /** Annule le bon resté sans effet après la mise en demeure ; le crédit du bon d'engagement revient. */
    @Transactional
    public BonCommandeOutput annuler(MotifEngagementInput input) {
        utilsService.hasPermission(Permissions.GERER_BUDGET_BON_COMMANDE);

        String motif = texte(input.motif(), 1000, "MOTIF_OBLIGATOIRE", "Indiquez le motif.");
        BonCommandeEntity commande = accessible(input.engagementId());
        if (!commande.annulable(LocalDate.now(horloge))) {
            throw new ConflitMetierException("BON_COMMANDE_NON_ANNULABLE", "Le bon " + commande.getNumero()
                    + (commande.getEtat() == EtatBonCommande.EN_DEMEURE ? " est en demeure jusqu'au "
                    + JOUR.format(commande.getEcheanceDemeure()) + "." : " ne s'annule qu'après une mise en demeure "
                    + "restée sans effet."));
        }
        annulation.restituer(dossiers.aModifier(commande.getEngagementId()), motif);
        annulation.annuler(commande, motif);
        return dossiers.commandes(List.of(commande)).getFirst();
    }

    private BonCommandeEntity accessible(UUID commandeId) {
        BonCommandeEntity commande = bonCommandeRepository.findById(commandeId)
                .orElseThrow(() -> new RessourceIntrouvableException("Ce bon de commande n'existe pas."));
        dossiers.accessible(commande.getEngagementId());
        return commande;
    }
}
