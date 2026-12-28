package com.sodepa.erp.budgetaire.engagement.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.commun.perimetre.Perimetre;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.depense.application.MessageBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.DestinatairesBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import com.sodepa.erp.budgetaire.engagement.application.EngagementsDesModules;
import com.sodepa.erp.budgetaire.engagement.application.EngagementsDesModules.DepenseAttribuee;
import com.sodepa.erp.budgetaire.engagement.application.outputs.PropositionOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.PropositionEngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.EngagementRepository;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.PropositionEngagementRepository;
import com.sodepa.erp.budgetaire.structure.infrastructure.entities.StructureBudgetaireEntity;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.fcfa;

/** Dépenses attribuées par les autres modules, à engager (US-BUD-242). */
@Service
@RequiredArgsConstructor
@Slf4j
public class PropositionEngagementAdapter implements EngagementsDesModules {

    private final PropositionEngagementRepository propositionRepository;
    private final EngagementRepository engagementRepository;
    private final LignesDepense lignes;
    private final DestinatairesBudget destinataires;
    private final PerimetreBudgetaire perimetre;
    private final CircuitReferentielBudgetaire circuit;
    private final UtilsService utilsService;
    private final ApplicationEventPublisher evenements;
    private final Clock horloge;

    @Override
    @Transactional
    public void proposer(DepenseAttribuee d) {
        StructureBudgetaireEntity structure = lignes.controlerSansPerimetre(
                List.of(new ImputationLigne(d.ligneId(), d.montant()))).structure();
        PropositionEngagementEntity p = propositionRepository.findByModuleAndDossierId(d.module(), d.dossierId())
                .orElseGet(() -> PropositionEngagementEntity.builder().id(UUID.randomUUID()).module(d.module())
                        .dossierId(d.dossierId()).build());
        if (engagee(p)) {
            throw new ConflitMetierException("DEPENSE_DEJA_ENGAGEE",
                    "Le dossier " + d.reference() + " a déjà son bon d'engagement.");
        }
        p.setReference(d.reference());
        p.setObjet(d.objet());
        p.setVisaId(d.visaId());
        p.setLigneId(d.ligneId());
        p.setStructureId(structure.getId());
        p.setMontant(d.montant());
        p.setBeneficiaire(d.beneficiaire());
        p.setFournisseurId(d.fournisseurId());
        p.setProposePar(utilsService.getCurrentUserData().userId());
        p.setProposeLe(horloge.instant());
        propositionRepository.saveAndFlush(p);
        Set<UUID> service = destinataires.serviceEngagement(structure);
        if (!service.isEmpty()) {
            evenements.publishEvent(new MessageBudget(service, "Engagement à établir", d.reference() + " — "
                    + d.objet() + " : " + fcfa(d.montant()) + ", attribué à " + d.beneficiaire() + "."));
        }
        log.info("Dossier {} {} proposé à l'engagement : {} FCFA.", d.module(), d.reference(), d.montant());
    }

    private boolean engagee(PropositionEngagementEntity p) {
        return p.getEngagementId() != null && engagementRepository.findById(p.getEngagementId())
                .filter(b -> b.getEtat() != EtatEngagement.ANNULE).isPresent();
    }

    PropositionEngagementEntity aEtablir(UUID propositionId) {
        PropositionEngagementEntity p = propositionRepository.findById(propositionId)
                .orElseThrow(() -> new RessourceIntrouvableException("Cette dépense attribuée n'existe pas."));
        perimetre.exigerAcces(p.getStructureId(), "Le dossier " + p.getReference());
        if (engagee(p)) {
            throw new ConflitMetierException("DEPENSE_DEJA_ENGAGEE",
                    "Le dossier " + p.getReference() + " a déjà son bon d'engagement.");
        }
        return p;
    }

    void etablie(PropositionEngagementEntity p, UUID engagementId) {
        p.setEngagementId(engagementId);
        propositionRepository.saveAndFlush(p);
    }

    @Transactional(readOnly = true)
    public List<PropositionOutput> propositions() {
        utilsService.hasPermission(Permissions.ETABLIR_BUDGET_ENGAGEMENT);

        Perimetre portee = perimetre.courant();
        List<PropositionEngagementEntity> aEngager = propositionRepository.aEngager(portee.toutes(), portee.pourRequete());
        LignesDepense.Descriptions descriptions = lignes.decrire(aEngager.stream()
                .map(PropositionEngagementEntity::getLigneId).collect(Collectors.toSet()));
        Map<UUID, String> structures = lignes.structures(aEngager.stream()
                .map(PropositionEngagementEntity::getStructureId).collect(Collectors.toSet()));
        NomsActeurs noms = circuit.noms(aEngager.stream().map(PropositionEngagementEntity::getProposePar));
        return aEngager.stream().map(p -> new PropositionOutput(p.getId(), p.getModule(), p.getDossierId(),
                p.getReference(), p.getObjet(), structures.get(p.getStructureId()), p.getVisaId(),
                descriptions.de(List.of(new ImputationLigne(p.getLigneId(), p.getMontant()))).getFirst(),
                p.getBeneficiaire(), p.getFournisseurId(), noms.de(p.getProposePar()), p.getProposeLe())).toList();
    }
}
