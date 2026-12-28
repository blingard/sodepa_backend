package com.sodepa.erp.budgetaire.engagement.infrastructure.adapter;

import com.sodepa.erp.budgetaire.depense.application.MessageBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.DestinatairesBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.NumerosDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.NumerosDepense.Prefixe;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.BonCommandeEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatBonCommande;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.BonCommandeRepository;
import com.sodepa.erp.budgetaire.parametre.application.ParametresEnVigueur;
import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.CodeParametre;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Set;
import java.util.UUID;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.fcfa;

/** Bon de commande lié à un bon d'engagement signé (US-BUD-211). */
@Component
@RequiredArgsConstructor
public class GenerationBonCommande {

    private final BonCommandeRepository bonCommandeRepository;
    private final NumerosDepense numeros;
    private final LignesDepense lignes;
    private final ParametresEnVigueur parametres;
    private final DestinatairesBudget destinataires;
    private final ApplicationEventPublisher evenements;

    /** Génère le bon et le transmet au Service des Marchés avec la date de signature. */
    BonCommandeEntity generer(EngagementEntity be, LocalDate signeLe) {
        int mois = parametres.valeur(CodeParametre.BON_COMMANDE_DELAI_EXECUTION, signeLe).intValue();
        BonCommandeEntity commande = bonCommandeRepository.saveAndFlush(BonCommandeEntity.builder()
                .id(UUID.randomUUID())
                .numero(numeros.suivant(Prefixe.BC, lignes.exercice(be.getExerciceId()), be.getStructureId()))
                .engagementId(be.getId()).etat(EtatBonCommande.TRANSMIS).signeLe(signeLe)
                .echeance(signeLe.plusMonths(mois)).build());
        Set<UUID> marches = destinataires.postes(DestinatairesBudget.POSTE_CHEF_MARCHES);
        if (!marches.isEmpty()) {
            evenements.publishEvent(new MessageBudget(marches, "Bon de commande signé", commande.getNumero() + " — "
                    + be.getObjet() + " : " + fcfa(be.getMontant()) + ", fournisseur " + be.getBeneficiaire()
                    + ", signé le " + DateTimeFormatter.ofPattern("dd/MM/yyyy").format(signeLe) + "."));
        }
        return commande;
    }

    /** Une livraison facturée met fin au délai : le bon de commande n'expire plus. */
    public void executer(UUID engagementId) {
        bonCommandeRepository.findByEngagementId(engagementId)
                .filter(c -> c.getEtat() != EtatBonCommande.ANNULE).ifPresent(c -> {
                    c.setEtat(EtatBonCommande.EXECUTE);
                    bonCommandeRepository.saveAndFlush(c);
                });
    }
}
