package com.sodepa.erp.budgetaire.engagement.infrastructure.adapter;

import com.sodepa.erp.budgetaire.depense.application.MessageBudget;
import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.DestinatairesBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.engagement.application.EngagementSigne;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.DecisionSignature;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtapeSignature;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.SignatureEngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.SupportCommande;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.EngagementRepository;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.SignatureEngagementRepository;
import com.sodepa.erp.share.UtilsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.fcfa;

/**
 * Fait avancer un bon d'engagement dans son circuit et prévient qui doit agir
 * (US-BUD-207 à US-BUD-209).
 *
 * <p>
 * L'ordre des étapes, le pouvoir de chacun et la structure viennent de la
 * procédure ; le circuit est donc porté par le budget, et non par le moteur de
 * validation générique, où chacun pourrait le reconfigurer.
 * </p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class CircuitSignatureEngagement {

    /** Dossiers que le Service Financier règle lui-même, sans attendre de facture (F-BUD-015). */
    private static final Set<TypeDepense> DOSSIER_AUX_FINANCES = EnumSet.of(TypeDepense.ETUDE, TypeDepense.FORMATION,
            TypeDepense.FOIRE, TypeDepense.OBSEQUES);

    private final EngagementRepository engagementRepository;
    private final SignatureEngagementRepository signatureRepository;
    private final GenerationBonCommande bonsCommande;
    private final LignesDepense lignes;
    private final DestinatairesBudget destinataires;
    private final UtilsService utilsService;
    private final ApplicationEventPublisher evenements;
    private final Clock horloge;

    /** Ouvre un nouveau cycle de signatures ; le transmetteur en franchit la première étape. */
    public void transmettre(EngagementEntity be) {
        be.setCycle(be.getCycle() + 1);
        be.setEtat(EtatEngagement.EN_SIGNATURE);
        be.setMotifRefus(null);
        tracer(be, EtapeSignature.SERVICE, DecisionSignature.TRANSMIS, null);
        attendre(be, be.getCircuit().etapes().getFirst());
        engagementRepository.saveAndFlush(be);
    }

    /** Vise ou signe l'étape attendue ; la dernière signature engage la SODEPA. */
    void franchir(EngagementEntity be) {
        EtapeSignature etape = be.getEtape();
        Optional<EtapeSignature> suivante = be.getCircuit().apres(etape);
        tracer(be, etape, suivante.isPresent() ? DecisionSignature.VISE : DecisionSignature.SIGNE, null);
        if (suivante.isPresent()) {
            attendre(be, suivante.get());
        } else {
            signer(be);
        }
        engagementRepository.saveAndFlush(be);
    }

    /** Un refus revient au service qui a établi le bon ; le crédit reste engagé (US-BUD-209). */
    void refuser(EngagementEntity be, String motif) {
        tracer(be, be.getEtape(), DecisionSignature.REFUSE, motif);
        be.setEtat(EtatEngagement.ETABLI);
        be.setEtape(null);
        be.setMotifRefus(motif);
        engagementRepository.saveAndFlush(be);
        prevenir(DestinatairesBudget.compte(be.getEtabliPar()), "Bon d'engagement refusé",
                be.getNumero() + " — " + be.getObjet() + " : " + motif);
        log.info("Bon {} refusé.", be.getNumero());
    }

    private void signer(EngagementEntity be) {
        be.setEtat(EtatEngagement.SIGNE);
        be.setEtape(null);
        be.setSignePar(moi());
        be.setSigneLe(horloge.instant());
        LocalDate signeLe = LocalDate.now(horloge);
        String commande = be.getSupport() == SupportCommande.BON_COMMANDE
                ? bonsCommande.generer(be, signeLe).getNumero() : null;
        if (DOSSIER_AUX_FINANCES.contains(be.getTypeDepense())) {
            be.setTransmisFinancesLe(horloge.instant());
            prevenir(destinataires.postes(DestinatairesBudget.POSTE_CHEF_FINANCIER), "Dossier à régler",
                    be.getNumero() + " — " + be.getTypeDepense().libelle() + ", " + be.getObjet() + " : "
                            + fcfa(be.getMontant()) + ", bénéficiaire " + be.getBeneficiaire() + ".");
        }
        if (be.getTypeDepense() != TypeDepense.PAIE) {
            prevenir(DestinatairesBudget.compte(be.getEtabliPar()), "Bon d'engagement signé",
                    be.getNumero() + " — " + be.getObjet() + " : " + fcfa(be.getMontant()) + ".");
        }
        engagementRepository.saveAndFlush(be);
        evenements.publishEvent(new EngagementSigne(be.getId(), be.getNumero(), be.getDossierModule(),
                be.getDossierId(), signeLe, commande));
        log.info("Bon {} signé.", be.getNumero());
    }

    private void attendre(EngagementEntity be, EtapeSignature etape) {
        be.setEtape(etape);
        if (be.getTypeDepense() == TypeDepense.PAIE) {
            return; // Un mois de paie fait des dizaines de bons : son écran prévient une fois pour tous.
        }
        prevenir(signataires(be, etape), etape.libelle() + " attendu" + (etape.libelle().startsWith("Signature") ? "e" : ""),
                be.getNumero() + " — " + be.getObjet() + " : " + fcfa(be.getMontant()) + ".");
    }

    private Set<UUID> signataires(EngagementEntity be, EtapeSignature etape) {
        return switch (etape) {
            case SDFBM -> destinataires.postes(DestinatairesBudget.POSTE_SDFBM);
            case DAF -> destinataires.postes(DestinatairesBudget.POSTE_DAF);
            case DG -> destinataires.postes(DestinatairesBudget.POSTE_DG);
            case DUO -> destinataires.ordonnateur(lignes.structure(be.getStructureId()));
            case SERVICE -> throw new IllegalStateException("La transmission n'attend personne.");
        };
    }

    private void tracer(EngagementEntity be, EtapeSignature etape, DecisionSignature decision, String motif) {
        signatureRepository.save(SignatureEngagementEntity.builder().id(UUID.randomUUID()).engagementId(be.getId())
                .cycle(be.getCycle()).etape(etape).decision(decision).acteur(moi()).le(horloge.instant()).motif(motif)
                .build());
    }

    private void prevenir(Set<UUID> comptes, String titre, String message) {
        if (!comptes.isEmpty()) {
            evenements.publishEvent(new MessageBudget(comptes, titre, message));
        }
    }

    private String moi() {
        return utilsService.getCurrentUserData().userId();
    }
}
