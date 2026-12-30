package com.sodepa.erp.budgetaire.cloture.infrastructure.adapter;

import com.sodepa.erp.budgetaire.cloture.application.inputs.ExporterClotureInput;
import com.sodepa.erp.budgetaire.cloture.application.inputs.ListerRestesInput;
import com.sodepa.erp.budgetaire.cloture.application.inputs.RefuserClotureInput;
import com.sodepa.erp.budgetaire.cloture.application.outputs.ClotureOutput;
import com.sodepa.erp.budgetaire.cloture.application.outputs.ReportOutput;
import com.sodepa.erp.budgetaire.cloture.application.outputs.ResteOutput;
import com.sodepa.erp.budgetaire.cloture.infrastructure.entities.NatureReport;
import com.sodepa.erp.budgetaire.cloture.infrastructure.entities.ReportEntity;
import com.sodepa.erp.budgetaire.cloture.infrastructure.repo.ReportRepository;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.commun.export.Colonne;
import com.sodepa.erp.budgetaire.commun.export.ExportListe;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.depense.application.MessageBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.DestinatairesBudget;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.fcfa;
import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/**
 * Clôture d'un exercice (US-BUD-407, F-BUD-040).
 *
 * <p>
 * Le chef du budget la demande quand plus rien ne reste, le DG la valide. Les
 * restes sont relus sous le verrou de l'exercice, que chaque opération du
 * journal partage : une dépense engagée entre la demande et la validation
 * empêche la clôture, et aucune ne passe après elle.
 * </p>
 *
 * <p>
 * Les crédits non consommés sont annulés de fait, l'exercice n'acceptant plus
 * d'opération : leur total est gardé, sans mouvement au journal. Ramener le
 * crédit ouvert au consommé porterait tous les taux d'exécution de l'année à
 * 100 % et fausserait le régime transitoire de la suivante, calculé dessus.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ClotureAdapter {

    private static final int RESTES_CITES = 10;

    private static final List<Colonne<ResteOutput>> RESTES = List.of(
            Colonne.texte("Reste", 24, ResteOutput::natureLibelle),
            Colonne.texte("Pièce", 22, ResteOutput::numero),
            Colonne.texte("Objet", 36, ResteOutput::objet),
            Colonne.texte("Bénéficiaire ou payeur", 24, ResteOutput::tiers),
            Colonne.texte("Structure", 24, ResteOutput::structure),
            Colonne.montant("Montant", ResteOutput::montant),
            Colonne.texte("Traitement", 14, r -> r.traite() ? "Reporté" : "À traiter"));
    private static final List<Colonne<ReportOutput>> REPORTS = List.of(
            Colonne.texte("Bon d'origine", 22, ReportOutput::engagementNumero),
            Colonne.texte("Objet", 36, ReportOutput::objet),
            Colonne.texte("Structure", 24, ReportOutput::structure),
            Colonne.texte("Report", 18, r -> r.nature() == NatureReport.ENGAGEMENT ? "Engagement" : "Reste à payer"),
            Colonne.montant("Montant", ReportOutput::montant),
            Colonne.texte("Décision", 14, r -> switch (r.etat()) {
                case PROPOSE -> "Proposé";
                case DECIDE -> "Décidé";
                case REFUSE -> "Refusé";
            }),
            Colonne.texte("Nouveau bon", 22, ReportOutput::engagementReporteNumero));

    private final ExerciceBudgetaireRepository exerciceRepository;
    private final ReportRepository reportRepository;
    private final RestesExercice restesExercice;
    private final FichesReport fiches;
    private final DestinatairesBudget destinataires;
    private final CircuitReferentielBudgetaire circuit;
    private final PerimetreBudgetaire perimetre;
    private final ExportListe export;
    private final ApplicationEventPublisher evenements;
    private final UtilsService utilsService;
    private final Clock horloge;

    @Transactional(readOnly = true)
    public ClotureOutput etatCloture(Integer annee) {
        utilsService.hasPermission(Permissions.GET_BUDGET_RAPPORT_INFO);

        return etat(aLire(annee));
    }

    /** À traiter d'abord : une fin d'année en compte des centaines, la page d'accueil n'en porte que le nombre (#278). */
    @Transactional(readOnly = true)
    public PageRecord<ResteOutput> listerRestes(ListerRestesInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_RAPPORT_INFO);

        List<ResteOutput> restes = restes(aLire(input.annee()));
        Pageable page = CircuitReferentielBudgetaire.page(input.pageable(), Sort.unsorted());
        int debut = (int) Math.min(page.getOffset(), restes.size());
        return CircuitReferentielBudgetaire.versPageRecord(new PageImpl<>(
                restes.subList(debut, Math.min(debut + page.getPageSize(), restes.size())), page, restes.size()));
    }

    private ExerciceBudgetaireEntity aLire(Integer annee) {
        if (!perimetre.courant().toutes()) {
            throw new AccesRefuseException("La clôture porte sur toutes les structures : elle est réservée au Service"
                    + " du Budget et à la Direction Générale.");
        }
        return exerciceRepository.findByAnnee(annee).orElseThrow(() -> inconnu(annee));
    }

    private List<ResteOutput> restes(ExerciceBudgetaireEntity e) {
        return restesExercice.lire(e, reportRepository.findByExerciceIdOrderByProposeLe(e.getId())).stream()
                .sorted(Comparator.comparing(ResteOutput::traite)).toList();
    }

    @Transactional(readOnly = true)
    public FichierExport exporterCloture(ExporterClotureInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_RAPPORT_INFO);

        ClotureOutput e = etatCloture(input.annee());
        List<String> contexte = List.of("Exercice " + e.annee() + (e.etat() == EtatExercice.CLOS ? ", clos" : ""),
                e.nonTraites() + " reste(s) à traiter pour " + fcfa(e.montantNonTraite()) + " · Crédits non consommés : "
                        + fcfa(e.creditsNonConsommes()), export.edition());
        return export.exporter("restes-" + e.annee(), input.format(), List.of(
                ExportListe.tableau("État des restes " + e.annee(), contexte, RESTES, restes(aLire(input.annee()))),
                ExportListe.tableau("Reports", List.of(), REPORTS, e.reports())));
    }

    @Transactional
    public ClotureOutput demanderCloture(Integer annee) {
        utilsService.hasPermission(Permissions.PREPARER_BUDGET_CLOTURE);

        ExerciceBudgetaireEntity exercice = aClore(annee);
        if (exercice.getClotureDemandeeLe() != null) {
            throw new ConflitMetierException("CLOTURE_DEJA_DEMANDEE",
                    "La clôture de " + annee + " attend déjà la décision du Directeur Général.");
        }
        exigerSansReste(exercice);
        exercice.setClotureDemandeePar(moi());
        exercice.setClotureDemandeeLe(horloge.instant());
        exercice.setClotureMotifRefus(null);
        exerciceRepository.saveAndFlush(exercice);
        prevenir(destinataires.detenteurs(Permissions.CLORE_BUDGET_EXERCICE), "Clôture de l'exercice " + annee,
                "Le Service du Budget demande la clôture de l'exercice : aucun reste n'est à traiter.");
        return etat(exercice);
    }

    /** L'exercice passe à l'état clos : le journal n'accepte plus que le paiement des dettes reportées. */
    @Transactional
    public ClotureOutput validerCloture(Integer annee) {
        utilsService.hasPermission(Permissions.CLORE_BUDGET_EXERCICE);

        ExerciceBudgetaireEntity exercice = demandee(annee);
        exigerSansReste(exercice);
        exercice.setCreditsAnnules(reportRepository.creditsNonConsommes(exercice.getId()));
        exercice.setEtat(EtatExercice.CLOS);
        exercice.setClosPar(moi());
        exercice.setClosLe(horloge.instant());
        exerciceRepository.saveAndFlush(exercice);
        prevenir(DestinatairesBudget.compte(exercice.getClotureDemandeePar()), "Exercice " + annee + " clos",
                "Le Directeur Général a validé la clôture. Crédits annulés : " + fcfa(exercice.getCreditsAnnules()) + ".");
        log.info("Exercice {} clos : {} FCFA de crédits annulés.", annee, exercice.getCreditsAnnules());
        return etat(exercice);
    }

    @Transactional
    public ClotureOutput refuserCloture(RefuserClotureInput input) {
        utilsService.hasPermission(Permissions.CLORE_BUDGET_EXERCICE);

        String motif = texte(input.motif(), 1000, "MOTIF_OBLIGATOIRE", "Indiquez le motif du refus.");
        ExerciceBudgetaireEntity exercice = demandee(input.annee());
        prevenir(DestinatairesBudget.compte(exercice.getClotureDemandeePar()), "Clôture de " + input.annee() + " refusée",
                motif);
        exercice.setClotureDemandeePar(null);
        exercice.setClotureDemandeeLe(null);
        exercice.setClotureMotifRefus(motif);
        exerciceRepository.saveAndFlush(exercice);
        return etat(exercice);
    }

    // ─── Contrôles ──────────────────────────────────────────────────────────

    /** L'exercice, verrouillé : les opérations en cours finissent d'abord, les suivantes attendent. */
    private ExerciceBudgetaireEntity aClore(Integer annee) {
        ExerciceBudgetaireEntity exercice = exerciceRepository.verrouillerAnnee(annee).orElseThrow(() -> inconnu(annee));
        if (exercice.getEtat() == EtatExercice.CLOS) {
            throw new ConflitMetierException("EXERCICE_CLOS", "L'exercice " + annee + " est déjà clos.");
        }
        if (exercice.getEtat() != EtatExercice.EXECUTOIRE) {
            throw new ConflitMetierException("BUDGET_NON_EXECUTOIRE",
                    "Le budget " + annee + " n'a jamais été exécutoire : il n'y a rien à clore.");
        }
        if (LocalDate.now(horloge).isBefore(exercice.getDateFin())) {
            throw new ConflitMetierException("CLOTURE_PREMATUREE", "L'exercice " + annee
                    + " se clôt à partir du 31 décembre " + annee + ".");
        }
        return exercice;
    }

    private ExerciceBudgetaireEntity demandee(Integer annee) {
        ExerciceBudgetaireEntity exercice = aClore(annee);
        if (exercice.getClotureDemandeeLe() == null) {
            throw new ConflitMetierException("CLOTURE_NON_DEMANDEE",
                    "Le Service du Budget n'a pas demandé la clôture de " + annee + ".");
        }
        if (moi().equals(exercice.getClotureDemandeePar())) {
            throw new ConflitMetierException("DECISION_PAR_LE_DEMANDEUR",
                    "Vous avez demandé cette clôture : une autre personne en décide.");
        }
        return exercice;
    }

    private void exigerSansReste(ExerciceBudgetaireEntity exercice) {
        List<ResteOutput> restes = restesExercice.lire(exercice,
                        reportRepository.findByExerciceIdOrderByProposeLe(exercice.getId())).stream()
                .filter(r -> !r.traite()).toList();
        if (!restes.isEmpty()) {
            long montant = restes.stream().mapToLong(ResteOutput::montant).sum();
            throw new ConflitMetierException("RESTES_NON_TRAITES", restes.size() + " reste(s) à traiter pour "
                    + fcfa(montant) + " avant de clore " + exercice.getAnnee()
                    + " : reportez-les, annulez-les ou libérez-les.", Map.of("nombre", restes.size(), "montant", montant,
                    "restes", restes.stream().limit(RESTES_CITES)
                            .map(r -> r.natureLibelle() + " " + r.numero() + " : " + fcfa(r.montant())).toList()));
        }
    }

    // ─── État ───────────────────────────────────────────────────────────────

    private ClotureOutput etat(ExerciceBudgetaireEntity e) {
        List<ReportEntity> reports = reportRepository.findByExerciceIdOrderByProposeLe(e.getId());
        List<ResteOutput> restes = restesExercice.lire(e, reports);
        List<ResteOutput> aTraiter = restes.stream().filter(r -> !r.traite()).toList();
        NomsActeurs noms = circuit.noms(Stream.of(e.getClotureDemandeePar(), e.getClosPar()));
        return new ClotureOutput(e.getAnnee(), e.getEtat(), e.getDateFin(), restes.size(), aTraiter.size(),
                aTraiter.stream().mapToLong(ResteOutput::montant).sum(), fiches.de(reports),
                e.getEtat() == EtatExercice.CLOS ? e.getCreditsAnnules() : reportRepository.creditsNonConsommes(e.getId()),
                exerciceRepository.findByAnnee(e.getAnnee() + 1).filter(s -> s.getEtat() == EtatExercice.EXECUTOIRE)
                        .isPresent(),
                noms.de(e.getClotureDemandeePar()), e.getClotureDemandeeLe(), e.getClotureMotifRefus(),
                noms.de(e.getClosPar()), e.getClosLe(), e.getEtat() == EtatExercice.EXECUTOIRE
                && e.getClotureDemandeeLe() != null && !moi().equals(e.getClotureDemandeePar()));
    }

    private void prevenir(Set<UUID> comptes, String titre, String message) {
        if (!comptes.isEmpty()) {
            evenements.publishEvent(new MessageBudget(comptes, titre, message));
        }
    }

    private String moi() {
        return utilsService.getCurrentUserData().userId();
    }

    private static RessourceIntrouvableException inconnu(Integer annee) {
        return new RessourceIntrouvableException("L'exercice " + annee + " n'existe pas.");
    }
}
