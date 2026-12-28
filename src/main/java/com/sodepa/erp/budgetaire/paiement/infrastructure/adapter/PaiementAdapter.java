package com.sodepa.erp.budgetaire.paiement.infrastructure.adapter;

import com.sodepa.erp.budgetaire.anomalie.infrastructure.adapter.AnomalieAdapter;
import com.sodepa.erp.budgetaire.anomalie.infrastructure.entities.TypeAnomalie;
import com.sodepa.erp.budgetaire.cloture.infrastructure.entities.EtatReport;
import com.sodepa.erp.budgetaire.cloture.infrastructure.entities.NatureReport;
import com.sodepa.erp.budgetaire.cloture.infrastructure.repo.ReportRepository;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.DossierEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.EngagementRepository;
import com.sodepa.erp.budgetaire.execution.application.inputs.PaiementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PieceOrigine;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.DemandeOperation;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.MoteurExecution;
import com.sodepa.erp.budgetaire.paiement.application.PaiementsDeLaTresorerie;
import com.sodepa.erp.budgetaire.paiement.application.PaiementsDeLaTresorerie.PaiementConstate;
import com.sodepa.erp.budgetaire.paiement.application.ResultatPaiement;
import com.sodepa.erp.budgetaire.paiement.application.inputs.ConstaterPaiementInput;
import com.sodepa.erp.budgetaire.paiement.application.outputs.PaiementOutput;
import com.sodepa.erp.budgetaire.paiement.infrastructure.entities.PaiementEntity;
import com.sodepa.erp.budgetaire.paiement.infrastructure.repo.PaiementRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.fcfa;
import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/**
 * Paiements constatés (US-BUD-216, F-BUD-034) : la Trésorerie paie, le budget
 * passe la dépense en « payé ».
 */
@Service
@RequiredArgsConstructor
public class PaiementAdapter implements PaiementsDeLaTresorerie {

    private final PaiementRepository paiementRepository;
    private final EngagementRepository engagementRepository;
    private final ReportRepository reportRepository;
    private final DossierEngagement dossiers;
    private final AnomalieAdapter anomalies;
    private final MoteurExecution moteur;
    private final CircuitReferentielBudgetaire circuit;
    private final UtilsService utilsService;
    private final ApplicationEventPublisher evenements;
    private final Clock horloge;

    /** Rend le paiement, ou un refus déjà signalé au chef du budget quand il dépasse le liquidé. */
    @Transactional
    public ResultatPaiement constater(ConstaterPaiementInput input) {
        utilsService.hasPermission(Permissions.CONSTATER_BUDGET_PAIEMENT);
        return enregistrer(input);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ResultatPaiement signaler(ConstaterPaiementInput input) {
        return enregistrer(input);
    }

    private ResultatPaiement enregistrer(ConstaterPaiementInput input) {
        String cle = texte(input.cle(), 150, "CLE_OBLIGATOIRE", "Indiquez la clé du paiement.");
        String reference = texte(input.reference(), 100, "REFERENCE_OBLIGATOIRE", "Indiquez la référence du paiement.");
        String numero = texte(input.engagement(), 60, "ENGAGEMENT_OBLIGATOIRE", "Indiquez le numéro du bon d'engagement.");
        if (input.montant() == null || input.montant() <= 0 || input.mode() == null) {
            throw new RequeteInvalideException("PAIEMENT_INCOMPLET", "Indiquez le montant et le mode du paiement.");
        }
        LocalDate aujourdhui = LocalDate.now(horloge);
        LocalDate date = input.datePaiement() == null ? aujourdhui : input.datePaiement();
        if (date.isAfter(aujourdhui)) {
            throw new RequeteInvalideException("DATE_FUTURE", "Un paiement se constate une fois fait.");
        }
        EngagementEntity be = dossiers.aModifier(engagementRepository.findByNumero(numero)
                .map(EngagementEntity::getId)
                .orElseThrow(() -> new RessourceIntrouvableException("Aucun bon d'engagement ne porte le numéro " + numero + ".")));

        if (be.getTypeDepense() == TypeDepense.CAISSE_B) {
            return ResultatPaiement.refuse("CAISSE_B_A_JUSTIFIER", "Le bon " + be.getNumero()
                    + " réapprovisionne la caisse B : ses dépenses sont payées à leur justification.", Map.of());
        }

        // Après le verrou du bon : deux envois simultanés du même paiement passent l'un après l'autre.
        Optional<PaiementEntity> connu = paiementRepository.findByCle(cle);
        if (connu.isPresent()) {
            return dejaConnu(connu.get(), be, input);
        }
        if (input.montant() > be.resteAPayer()) {
            String motif = "Paiement " + reference + " de " + fcfa(input.montant()) + " refusé : il ne reste que "
                    + fcfa(be.resteAPayer()) + " liquidés à payer sur le bon " + be.getNumero() + ".";
            anomalies.signaler(TypeAnomalie.PAIEMENT_REFUSE, cle, motif);
            return ResultatPaiement.refuse("PAIEMENT_EXCESSIF", motif,
                    Map.of("resteAPayer", be.resteAPayer(), "demande", input.montant()));
        }
        PaiementEntity paiement = paiementRepository.saveAndFlush(PaiementEntity.builder().id(UUID.randomUUID())
                .cle(cle).engagementId(be.getId()).montant(input.montant()).datePaiement(date).mode(input.mode())
                .reference(reference).constatePar(utilsService.getCurrentUserData().userId())
                .constateLe(horloge.instant()).build());
        PaiementInput operation = new PaiementInput("PAIEMENT:" + paiement.getId(),
                new PieceOrigine("TRESORERIE", input.mode().name(), reference), date, be.cle(),
                ImputationLigne.pourLeJournal(ImputationLigne.repartir(input.montant(), be.getImputations(),
                        moteur.resteAPayer(be.cle()))));
        boolean reporte = reportRepository.existsByEngagementIdAndNatureAndEtat(be.getId(), NatureReport.PAIEMENT,
                EtatReport.DECIDE);
        moteur.executer(reporte ? DemandeOperation.paiementReporte(operation) : DemandeOperation.paiement(operation))
                .exigerAcceptee();
        be.setMontantPaye(be.getMontantPaye() + input.montant());
        be.suivreSesMontants();
        engagementRepository.saveAndFlush(be);
        if (be.getDossierId() != null) {
            evenements.publishEvent(new PaiementConstate(be.getDossierModule(), be.getDossierId(), be.getId(),
                    input.montant(), engagementRepository.findByDossierModuleAndDossierIdAndEtatNot(be.getDossierModule(),
                            be.getDossierId(), EtatEngagement.ANNULE).stream()
                    .allMatch(b -> b.getEtat() == EtatEngagement.PAYE)));
        }
        return ResultatPaiement.constate(sorties(be, List.of(paiement)).getFirst());
    }

    private ResultatPaiement dejaConnu(PaiementEntity connu, EngagementEntity be, ConstaterPaiementInput input) {
        if (!connu.getEngagementId().equals(be.getId()) || !connu.getMontant().equals(input.montant())) {
            return ResultatPaiement.refuse("CLE_DE_PAIEMENT_REUTILISEE",
                    "La clé " + connu.getCle() + " désigne déjà un autre paiement.", Map.of());
        }
        return ResultatPaiement.constate(sorties(be, List.of(connu)).getFirst());
    }

    @Transactional(readOnly = true)
    public List<PaiementOutput> lister(UUID engagementId) {
        utilsService.hasPermission(Permissions.GET_BUDGET_ENGAGEMENT_INFO);
        EngagementEntity be = dossiers.accessible(engagementId);
        return sorties(be, paiementRepository.findByEngagementIdOrderByDatePaiementAscConstateLeAsc(be.getId()));
    }

    private List<PaiementOutput> sorties(EngagementEntity be, List<PaiementEntity> paiements) {
        NomsActeurs noms = circuit.noms(paiements.stream().map(PaiementEntity::getConstatePar));
        return paiements.stream().map(p -> new PaiementOutput(p.getId(), be.getId(), be.getNumero(), p.getMontant(),
                p.getDatePaiement(), p.getMode(), p.getReference(), noms.de(p.getConstatePar()), p.getConstateLe(),
                be.resteAPayer())).toList();
    }
}
