package com.sodepa.erp.budgetaire.cloture.infrastructure.adapter;

import com.sodepa.erp.budgetaire.cloture.application.inputs.DeciderReportsInput;
import com.sodepa.erp.budgetaire.cloture.application.inputs.DesignerLigneInput;
import com.sodepa.erp.budgetaire.cloture.application.inputs.ProposerReportsInput;
import com.sodepa.erp.budgetaire.cloture.application.inputs.ProposerReportsInput.ResteAReporter;
import com.sodepa.erp.budgetaire.cloture.application.outputs.ReportOutput;
import com.sodepa.erp.budgetaire.cloture.infrastructure.entities.EtatReport;
import com.sodepa.erp.budgetaire.cloture.infrastructure.entities.LigneReport;
import com.sodepa.erp.budgetaire.cloture.infrastructure.entities.NatureReport;
import com.sodepa.erp.budgetaire.cloture.infrastructure.entities.ReportEntity;
import com.sodepa.erp.budgetaire.cloture.infrastructure.repo.ReportRepository;
import com.sodepa.erp.budgetaire.depense.application.MessageBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.DestinatairesBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.AnnulationEngagementAdapter;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.EtablissementEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.EngagementRepository;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.MoteurExecution;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.ligne.application.LigneSuivie;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.fcfa;
import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/**
 * Report des restes sur l'exercice suivant (US-BUD-408, RG-BUD-032).
 *
 * <p>
 * Reporter un engagement, c'est le solder ici et l'établir là-bas, déjà signé,
 * avec la référence du bon d'origine : la commande est faite, seul son crédit
 * change d'année. Il se prend sur le crédit de l'exercice suivant, et peut
 * donc être refusé faute de disponible. Les deux écritures passent ensemble ou
 * pas du tout.
 * </p>
 *
 * <p>
 * Reporter un reste à payer ne déplace rien : la dépense est de l'exercice
 * clos, qui accepte encore le constat de son paiement.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ReportAdapter {

    private static final int LOT_MAX = 100;

    private final ReportRepository reportRepository;
    private final ExerciceBudgetaireRepository exerciceRepository;
    private final EngagementRepository engagementRepository;
    private final LigneBudgetaireRepository ligneRepository;
    private final EtablissementEngagement etablissement;
    private final AnnulationEngagementAdapter annulation;
    private final MoteurExecution moteur;
    private final FichesReport fiches;
    private final LignesDepense lignes;
    private final DestinatairesBudget destinataires;
    private final ApplicationEventPublisher evenements;
    private final UtilsService utilsService;
    private final Clock horloge;

    @Transactional
    public List<ReportOutput> proposerReports(ProposerReportsInput input) {
        utilsService.hasPermission(Permissions.PREPARER_BUDGET_CLOTURE);

        ExerciceBudgetaireEntity exercice = executoire(input.annee());
        List<ReportEntity> proposes = new ArrayList<>();
        for (ResteAReporter reste : lot(input.restes())) {
            EngagementEntity be = engagementRepository.verrouiller(reste.engagementId())
                    .filter(b -> b.getExerciceId().equals(exercice.getId()))
                    .orElseThrow(() -> new RessourceIntrouvableException("Ce bon d'engagement n'est pas de l'exercice "
                            + input.annee() + "."));
            if (reportRepository.existsByEngagementIdAndNatureAndEtatNot(be.getId(), reste.nature(), EtatReport.REFUSE)) {
                throw new ConflitMetierException("REPORT_DEJA_PROPOSE",
                        "Le report du bon " + be.getNumero() + " est déjà proposé ou décidé.");
            }
            long montant = aReporter(be, reste.nature());
            proposes.add(reportRepository.saveAndFlush(ReportEntity.builder().id(UUID.randomUUID())
                    .exerciceId(exercice.getId()).engagementId(be.getId()).nature(reste.nature()).montant(montant)
                    .etat(EtatReport.PROPOSE).proposePar(moi()).proposeLe(horloge.instant())
                    .lignes(reste.nature() == NatureReport.PAIEMENT ? new ArrayList<>()
                            : correspondances(be, input.annee(), Map.of())).build()));
        }
        prevenir(destinataires.detenteurs(Permissions.CLORE_BUDGET_EXERCICE), "Reports de l'exercice " + input.annee(),
                proposes.size() + " report(s) attendent votre décision.");
        return fiches.de(proposes);
    }

    /** Désigne la ligne de l'exercice suivant quand aucune ne correspond. */
    @Transactional
    public ReportOutput designerLigne(DesignerLigneInput input) {
        utilsService.hasPermission(Permissions.PREPARER_BUDGET_CLOTURE);

        ReportEntity report = propose(input.annee(), input.reportId());
        List<LigneReport> parts = new ArrayList<>(report.getLignes());
        int rang = IntStream.range(0, parts.size()).filter(i -> parts.get(i).ligneSourceId().equals(input.ligneSourceId()))
                .findFirst().orElseThrow(() -> new RessourceIntrouvableException("Ce report ne porte pas sur cette ligne."));
        LigneSuivie source = ligneRepository.suivies(Set.of(input.ligneSourceId())).getFirst();
        LigneSuivie cible = Optional.ofNullable(input.ligneCibleId())
                .flatMap(id -> ligneRepository.suivies(Set.of(id)).stream().findFirst())
                .orElseThrow(() -> new RequeteInvalideException("LIGNE_INTROUVABLE", "Indiquez la ligne qui reprend ce report."));
        boolean suivante = exerciceRepository.findByAnnee(input.annee() + 1).map(ExerciceBudgetaireEntity::getId)
                .filter(ligneRepository.findById(cible.id()).orElseThrow().getExerciceId()::equals).isPresent();
        if (!suivante || cible.sens() != SensBudgetaire.DEPENSE || !cible.structureId().equals(source.structureId())) {
            throw new RequeteInvalideException("LIGNE_DE_REPORT_INVALIDE", "Choisissez une ligne de dépense de "
                    + source.structure() + " dans le budget " + (input.annee() + 1) + ".");
        }
        parts.set(rang, new LigneReport(input.ligneSourceId(), cible.id(), parts.get(rang).montant()));
        report.setLignes(parts);
        return fiches.de(List.of(reportRepository.saveAndFlush(report))).getFirst();
    }

    /** Décision du DG, pour un ou plusieurs reports : tous passent, ou aucun. */
    @Transactional
    public List<ReportOutput> deciderReports(DeciderReportsInput input) {
        utilsService.hasPermission(Permissions.CLORE_BUDGET_EXERCICE);

        String motif = input.accepter() ? null
                : texte(input.motif(), 1000, "MOTIF_OBLIGATOIRE", "Indiquez le motif du refus.");
        executoire(input.annee());
        List<ReportEntity> decides = new ArrayList<>();
        for (UUID id : new TreeSet<>(lot(input.reportIds()))) {
            ReportEntity report = propose(input.annee(), id);
            if (moi().equals(report.getProposePar())) {
                throw new ConflitMetierException("DECISION_PAR_LE_DEMANDEUR",
                        "Vous avez proposé ce report : une autre personne en décide.");
            }
            if (input.accepter()) {
                reporter(report, input.annee());
            }
            report.setDecidePar(moi());
            report.setDecideLe(horloge.instant());
            report.setMotifRefus(motif);
            report.setEtat(input.accepter() ? EtatReport.DECIDE : EtatReport.REFUSE);
            decides.add(reportRepository.saveAndFlush(report));
        }
        List<ReportOutput> sorties = fiches.de(decides);
        decides.stream().map(ReportEntity::getProposePar).distinct().forEach(p -> prevenir(DestinatairesBudget.compte(p),
                "Reports de l'exercice " + input.annee(), input.accepter() ? decides.size() + " report(s) décidé(s)."
                        : decides.size() + " report(s) refusé(s) : " + motif));
        return sorties;
    }

    // ─── Report ─────────────────────────────────────────────────────────────

    private void reporter(ReportEntity report, int annee) {
        EngagementEntity be = engagementRepository.verrouiller(report.getEngagementId()).orElseThrow();
        report.setMontant(aReporter(be, report.getNature()));
        if (report.getNature() == NatureReport.PAIEMENT) {
            return;
        }
        if (exerciceRepository.findByAnnee(annee + 1).filter(e -> e.getEtat() == EtatExercice.EXECUTOIRE).isEmpty()) {
            throw new ConflitMetierException("EXERCICE_SUIVANT_NON_EXECUTOIRE", "Le budget " + (annee + 1)
                    + " n'est pas exécutoire : il ne peut pas encore reprendre le bon " + be.getNumero() + ".");
        }
        // Une liquidation a pu passer depuis la proposition, une ligne être créée : seules les désignations restent.
        Map<UUID, UUID> designees = new HashMap<>();
        report.getLignes().stream().filter(l -> l.ligneCibleId() != null)
                .forEach(l -> designees.put(l.ligneSourceId(), l.ligneCibleId()));
        List<LigneReport> parts = correspondances(be, annee, designees);
        parts.stream().filter(l -> l.ligneCibleId() == null).findFirst().ifPresent(l -> {
            throw new ConflitMetierException("LIGNE_A_DESIGNER", "Le bon " + be.getNumero() + " porte sur une ligne sans "
                    + "équivalent dans le budget " + (annee + 1) + " : désignez celle qui la reprend.",
                    Map.of("ligne", lignes.nommer(Set.of(l.ligneSourceId())).get(l.ligneSourceId())));
        });
        report.setLignes(parts);
        Map<UUID, Long> parCible = new LinkedHashMap<>();
        parts.forEach(l -> parCible.merge(l.ligneCibleId(), l.montant(), Long::sum));

        // Le bon d'origine se solde d'abord : les lignes se verrouillent dans l'ordre des exercices.
        annulation.solderPourReport(be, "Reporté sur l'exercice " + (annee + 1) + ".");
        EngagementEntity repris = etablissement.reporter(be, parCible.entrySet().stream()
                .map(e -> new ImputationLigne(e.getKey(), e.getValue())).toList(), report.getProposePar());
        reportRepository.rattacherCommande(be.getId(), repris.getId());
        report.setEngagementReporteId(repris.getId());
        prevenir(destinataires.serviceEngagement(lignes.structure(be.getStructureId())), "Engagement reporté",
                be.getNumero() + " — " + be.getObjet() + " : " + fcfa(report.getMontant()) + " passent sur le bon "
                        + repris.getNumero() + ".");
        log.info("Bon {} reporté sur {} : {} FCFA.", be.getNumero(), repris.getNumero(), report.getMontant());
    }

    /** Ce qu'il reste à reporter ; refuse un bon sans reste, ou qui ne se reporte pas. */
    private static long aReporter(EngagementEntity be, NatureReport nature) {
        long reste = nature == NatureReport.PAIEMENT ? be.resteAPayer() : be.resteALiquider();
        if (nature == NatureReport.ENGAGEMENT && !RestesExercice.reportable(be)) {
            throw new ConflitMetierException("BON_NON_REPORTABLE", "Le bon " + be.getNumero() + " ("
                    + be.getTypeDepense().libelle() + ", " + be.getEtat().libelle().toLowerCase(Locale.ROOT)
                    + ") ne se reporte pas : liquidez-le, justifiez-le ou annulez-le.");
        }
        if (reste <= 0) {
            throw new ConflitMetierException("SANS_RESTE", "Le bon " + be.getNumero() + " n'a plus rien à reporter.");
        }
        return reste;
    }

    /** Reste du bon, ligne par ligne, avec la ligne qui le reprend si elle existe. */
    private List<LigneReport> correspondances(EngagementEntity be, int annee, Map<UUID, UUID> designees) {
        Optional<UUID> suivant = exerciceRepository.findByAnnee(annee + 1).map(ExerciceBudgetaireEntity::getId);
        return moteur.resteALiquider(be.cle()).entrySet().stream().map(e -> new LigneReport(e.getKey(),
                Optional.ofNullable(designees.get(e.getKey()))
                        .or(() -> suivant.flatMap(s -> reportRepository.correspondante(e.getKey(), s))).orElse(null),
                e.getValue())).collect(Collectors.toCollection(ArrayList::new));
    }

    // ─── Outils ─────────────────────────────────────────────────────────────

    private ReportEntity propose(Integer annee, UUID reportId) {
        UUID exerciceId = executoire(annee).getId();
        ReportEntity report = reportRepository.verrouiller(reportId).filter(r -> r.getExerciceId().equals(exerciceId))
                .orElseThrow(() -> new RessourceIntrouvableException("Ce report n'existe pas."));
        if (report.getEtat() != EtatReport.PROPOSE) {
            throw new ConflitMetierException("REPORT_DEJA_DECIDE", "Ce report est déjà décidé.");
        }
        return report;
    }

    private ExerciceBudgetaireEntity executoire(Integer annee) {
        ExerciceBudgetaireEntity exercice = exerciceRepository.findByAnnee(annee)
                .orElseThrow(() -> new RessourceIntrouvableException("L'exercice " + annee + " n'existe pas."));
        if (exercice.getEtat() != EtatExercice.EXECUTOIRE) {
            throw new ConflitMetierException(exercice.getEtat() == EtatExercice.CLOS ? "EXERCICE_CLOS"
                    : "BUDGET_NON_EXECUTOIRE", "Les reports se décident pendant l'exécution de l'exercice, avant sa clôture.");
        }
        return exercice;
    }

    private static <T> List<T> lot(List<T> elements) {
        if (elements == null || elements.isEmpty() || elements.size() > LOT_MAX) {
            throw new RequeteInvalideException("REPORTS_OBLIGATOIRES", "Choisissez de 1 à " + LOT_MAX + " restes.");
        }
        return elements;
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
