package com.sodepa.erp.budgetaire.programmation.infrastructure.adapter;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.sodepa.erp.budgetaire.campagne.application.ActeurCampagne;
import com.sodepa.erp.budgetaire.campagne.application.EtapeCampagne;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.CampagneEnCours;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.ChronogrammeCampagne;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.DestinatairesCampagne;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.commun.export.Colonne;
import com.sodepa.erp.budgetaire.commun.export.ColonneExport;
import com.sodepa.erp.budgetaire.commun.export.ColonneExport.NatureColonne;
import com.sodepa.erp.budgetaire.commun.export.ExportListe;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.commun.perimetre.Perimetre;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.CompteursAuJour;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.CompteursAuJour.Periode;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.indicateur.application.outputs.IndicateurSuiviOutput;
import com.sodepa.erp.budgetaire.indicateur.infrastructure.adapter.IndicateurAdapter;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;
import com.sodepa.erp.budgetaire.programmation.application.ContenuEvaluation;
import com.sodepa.erp.budgetaire.programmation.application.ContenuEvaluation.IndicateurEvalue;
import com.sodepa.erp.budgetaire.programmation.application.ContenuEvaluation.ProgrammeEvalue;
import com.sodepa.erp.budgetaire.programmation.application.EtatDossier;
import com.sodepa.erp.budgetaire.programmation.application.inputs.ExporterCampagneInput;
import com.sodepa.erp.budgetaire.programmation.application.inputs.RedigerEvaluationInput;
import com.sodepa.erp.budgetaire.programmation.application.outputs.EvaluationOutput;
import com.sodepa.erp.budgetaire.programmation.infrastructure.entities.AnalyseProgramme;
import com.sodepa.erp.budgetaire.programmation.infrastructure.entities.EvaluationEntity;
import com.sodepa.erp.budgetaire.programmation.infrastructure.repo.EvaluationRepository;
import com.sodepa.erp.budgetaire.rapport.application.ContenuRapport.ExecutionDepenses;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/**
 * Rapport d'évaluation de l'exécution (US-BUD-504).
 *
 * <p>
 * Ses chiffres suivent le journal des mouvements jusqu'au dépôt, qui les fige :
 * la programmation s'appuie sur eux, ils ne doivent plus bouger ensuite.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EvaluationAdapter {

    /** À lui : la forme figée ne doit pas dépendre des réglages JSON des routes. */
    private static final ObjectMapper JSON = new ObjectMapper().registerModule(new JavaTimeModule());

    private final EvaluationRepository evaluationRepository;
    private final ExerciceBudgetaireRepository exerciceRepository;
    private final LigneBudgetaireRepository ligneRepository;
    private final CompteursAuJour compteurs;
    private final IndicateurAdapter indicateurs;
    private final CampagneEnCours enCours;
    private final ChronogrammeCampagne chronogramme;
    private final ProgrammesCampagne programmes;
    private final DestinatairesCampagne destinataires;
    private final CircuitReferentielBudgetaire circuit;
    private final ExportListe export;
    private final UtilsService utilsService;
    private final Clock horloge;

    @Transactional(readOnly = true)
    public EvaluationOutput consulterEvaluation(Integer annee) {
        utilsService.hasPermission(Permissions.GET_BUDGET_CAMPAGNE_INFO);
        return fiche(enCours.exercice(annee));
    }

    @Transactional
    public EvaluationOutput genererEvaluation(Integer annee) {
        utilsService.hasPermission(Permissions.EVALUER_BUDGET_EXECUTION);
        ExerciceBudgetaireEntity exercice = enCours.ouverte(annee);
        if (evaluationRepository.findByExerciceId(exercice.getId()).isPresent()) {
            throw new ConflitMetierException("RAPPORT_GENERE", "Le rapport d'évaluation est déjà généré.");
        }
        evalue(annee);
        evaluationRepository.saveAndFlush(EvaluationEntity.builder().id(UUID.randomUUID()).exerciceId(exercice.getId())
                .etat(EtatDossier.BROUILLON).genereePar(moi()).genereeLe(horloge.instant()).build());
        return fiche(exercice);
    }

    /** Chaque auteur enregistre les analyses qu'il a rédigées ; celles des autres restent. */
    @Transactional
    public EvaluationOutput redigerEvaluation(RedigerEvaluationInput input) {
        utilsService.hasPermission(Permissions.EVALUER_BUDGET_EXECUTION);
        ExerciceBudgetaireEntity exercice = enCours.ouverte(input.annee());
        EvaluationEntity rapport = brouillon(exercice);
        rapport.setSynthese(input.synthese() == null || input.synthese().isBlank() ? null
                : texte(input.synthese(), 8000, "SYNTHESE_TROP_LONGUE", "Raccourcissez la synthèse."));
        for (RedigerEvaluationInput.Analyse a : input.analyses() == null ? List.<RedigerEvaluationInput.Analyse>of()
                : input.analyses()) {
            programmes.programme(a.programmeId());
            Optional<AnalyseProgramme> actuelle = rapport.getAnalyses().stream()
                    .filter(x -> x.getProgrammeId().equals(a.programmeId())).findFirst();
            boolean vide = a.analyse() == null || a.analyse().isBlank();
            if (actuelle.isPresent() && !vide && actuelle.get().getAnalyse().equals(a.analyse().strip())) {
                continue;
            }
            actuelle.ifPresent(rapport.getAnalyses()::remove);
            if (!vide) {
                rapport.getAnalyses().add(new AnalyseProgramme(a.programmeId(), texte(a.analyse(), 4000,
                        "ANALYSE_TROP_LONGUE", "Raccourcissez l'analyse."), moi(), horloge.instant()));
            }
        }
        evaluationRepository.saveAndFlush(rapport);
        return fiche(exercice);
    }

    /** Fige les chiffres et livre l'étape 8. */
    @Transactional
    public EvaluationOutput deposerEvaluation(Integer annee) {
        utilsService.hasPermission(Permissions.EVALUER_BUDGET_EXECUTION);
        ExerciceBudgetaireEntity exercice = enCours.ouverte(annee);
        EvaluationEntity rapport = brouillon(exercice);
        if (rapport.getSynthese() == null) {
            throw new ConflitMetierException("SYNTHESE_OBLIGATOIRE", "Rédigez la synthèse avant de déposer le rapport.");
        }
        rapport.setContenu(ecrire(calculer(evalue(annee))));
        rapport.setEtat(EtatDossier.VALIDE);
        rapport.setDeposeePar(moi());
        rapport.setDeposeeLe(horloge.instant());
        evaluationRepository.saveAndFlush(rapport);
        chronogramme.faite(exercice.getId(), EtapeCampagne.EVALUATION);
        Set<UUID> comptes = destinataires.comptes(ActeurCampagne.CHEFS_DE_PROGRAMME, exercice.getId());
        comptes.addAll(destinataires.comptes(ActeurCampagne.GROUPE_DE_TRAVAIL, exercice.getId()));
        destinataires.prevenir(comptes, moi(), "Rapport d'évaluation déposé", "Le rapport d'évaluation de l'exécution "
                + (annee - 1) + " est dans la campagne " + annee + ".");
        log.info("Rapport d'évaluation de la campagne {} déposé.", annee);
        return fiche(exercice);
    }

    /** Une rangée par programme. */
    private record LigneEvaluation(String programme, ExecutionDepenses d, String analyse) {
    }

    private record LigneIndicateur(String programme, IndicateurEvalue i) {
    }

    @Transactional(readOnly = true)
    public FichierExport exporterEvaluation(ExporterCampagneInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_CAMPAGNE_INFO);
        EvaluationOutput e = fiche(enCours.exercice(input.annee()));
        if (e.contenu() == null) {
            throw new RessourceIntrouvableException("Le rapport d'évaluation n'est pas encore généré.");
        }
        Map<UUID, String> analyses = e.analyses().stream().collect(Collectors.toMap(
                EvaluationOutput.AnalyseOutput::programmeId, EvaluationOutput.AnalyseOutput::analyse));
        List<LigneEvaluation> lignes = new ArrayList<>(e.contenu().programmes().stream()
                .map(p -> new LigneEvaluation(p.code() + " — " + p.libelle(), p.depenses(),
                        analyses.get(p.programmeId()))).toList());
        lignes.add(new LigneEvaluation("Total", e.contenu().total(), null));
        List<String> contexte = new ArrayList<>(List.of("Chiffres arrêtés au "
                + DateTimeFormatter.ofPattern("dd/MM/yyyy").format(e.contenu().arreteAu())
                + (e.etat() == EtatDossier.VALIDE ? "" : " — rapport provisoire")));
        if (e.synthese() != null) {
            contexte.add("Synthèse : " + e.synthese());
        }
        contexte.add(export.edition());
        return export.exporter("evaluation-" + e.contenu().annee(), input.format(), List.of(
                ExportListe.tableau("Évaluation de l'exécution " + e.contenu().annee(), contexte, List.of(
                        Colonne.texte("Programme", 30, LigneEvaluation::programme),
                        Colonne.montant("Crédit", l -> l.d().credit()), Colonne.montant("Engagé", l -> l.d().engage()),
                        Colonne.montant("Liquidé", l -> l.d().liquide()),
                        taux("Engagement", l -> l.d().tauxEngagement()), taux("Exécution", l -> l.d().tauxExecution()),
                        Colonne.texte("Analyse", 46, LigneEvaluation::analyse)), lignes),
                ExportListe.tableau("Indicateurs", List.of(), List.of(
                        Colonne.texte("Programme", 12, LigneIndicateur::programme),
                        Colonne.texte("Élément", 34, l -> l.i().element()),
                        Colonne.texte("Indicateur", 34, l -> l.i().libelle()),
                        Colonne.texte("Cible", 14, l -> nombre(l.i().cible(), l.i().unite())),
                        Colonne.texte("Valeur", 14, l -> l.i().valeur() == null ? "Non renseignée"
                                : nombre(l.i().valeur(), l.i().unite())),
                        taux("Atteinte", l -> l.i().taux())), e.contenu().programmes().stream()
                        .flatMap(p -> p.indicateurs().stream().map(i -> new LigneIndicateur(p.code(), i))).toList())));
    }

    // ─── Calcul ─────────────────────────────────────────────────────────────

    /** Exécution de l'exercice à la date du jour, ou à sa fin s'il est terminé. */
    private ContenuEvaluation calculer(ExerciceBudgetaireEntity exercice) {
        LocalDate jour = LocalDate.now(horloge);
        LocalDate arreteAu = jour.isAfter(exercice.getDateFin()) ? exercice.getDateFin() : jour;
        ProgrammesCampagne.Nomenclature nomenclature = programmes.nomenclature();
        Map<UUID, Periode> periodes = compteurs.lire(exercice.getId(), exercice.getDateDebut(), arreteAu);
        Map<UUID, List<Periode>> parProgramme = new HashMap<>();
        ligneRepository.suivies(exercice.getId(), null, SensBudgetaire.DEPENSE, true, Perimetre.GLOBAL.pourRequete())
                .forEach(l -> parProgramme.computeIfAbsent(nomenclature.programmeDe(l.elementId()), k -> new ArrayList<>())
                        .add(periodes.getOrDefault(l.id(), Periode.VIDE)));
        Map<UUID, List<IndicateurEvalue>> valeurs = indicateurs(exercice, nomenclature);
        List<ProgrammeEvalue> evalues = nomenclature.parId().values().stream()
                .filter(e -> e.getNiveau() == NiveauProgrammatique.PROGRAMME)
                .filter(e -> parProgramme.containsKey(e.getId()) || valeurs.containsKey(e.getId()))
                .sorted(Comparator.comparing(ElementProgrammatiqueEntity::getCode))
                .map(e -> new ProgrammeEvalue(e.getId(), e.getCode(), e.getLibelle(),
                        ExecutionDepenses.de(parProgramme.getOrDefault(e.getId(), List.of())),
                        valeurs.getOrDefault(e.getId(), List.of()))).toList();
        return new ContenuEvaluation(exercice.getAnnee(), arreteAu, ExecutionDepenses.de(parProgramme.values().stream()
                .flatMap(List::stream).toList()), evalues);
    }

    /** Dernière valeur saisie de chaque indicateur, par programme. */
    private Map<UUID, List<IndicateurEvalue>> indicateurs(ExerciceBudgetaireEntity exercice,
                                                          ProgrammesCampagne.Nomenclature nomenclature) {
        Map<String, IndicateurSuiviOutput> derniers = new LinkedHashMap<>();
        Map<String, Integer> trimestres = new HashMap<>();
        for (int t = 1; t <= 4; t++) {
            for (IndicateurSuiviOutput i : indicateurs.lirePourLeRapport(exercice.getId(), t)) {
                String cle = i.elementId() + i.indicateur();
                if (i.valeur() != null) {
                    derniers.put(cle, i);
                    trimestres.put(cle, t);
                } else {
                    derniers.putIfAbsent(cle, i);
                }
            }
        }
        Map<UUID, List<IndicateurEvalue>> parProgramme = new HashMap<>();
        derniers.forEach((cle, i) -> parProgramme.computeIfAbsent(nomenclature.programmeDe(i.elementId()),
                k -> new ArrayList<>()).add(new IndicateurEvalue(i.elementCode() + " — " + i.elementLibelle(),
                i.indicateur(), i.unite(), i.cible(), i.valeur(), i.tauxAtteinte(), trimestres.get(cle))));
        return parProgramme;
    }

    // ─── Règles et sorties ──────────────────────────────────────────────────

    private ExerciceBudgetaireEntity evalue(int annee) {
        return exerciceRepository.findByAnnee(annee - 1)
                .filter(x -> x.getEtat() == EtatExercice.EXECUTOIRE || x.getEtat() == EtatExercice.CLOS)
                .orElseThrow(() -> new ConflitMetierException("BUDGET_NON_EXECUTOIRE",
                        "Le budget " + (annee - 1) + " n'a pas été exécuté dans l'ERP : il n'y a rien à évaluer."));
    }

    private EvaluationEntity brouillon(ExerciceBudgetaireEntity exercice) {
        EvaluationEntity rapport = evaluationRepository.findByExerciceId(exercice.getId())
                .orElseThrow(() -> new ConflitMetierException("RAPPORT_NON_GENERE", "Générez d'abord le rapport."));
        if (rapport.getEtat() != EtatDossier.BROUILLON) {
            throw new ConflitMetierException("DOSSIER_FIGE", "Le rapport d'évaluation est déposé : il ne change plus.");
        }
        return rapport;
    }

    private EvaluationOutput fiche(ExerciceBudgetaireEntity exercice) {
        boolean evalue = enCours.estOuverte(exercice)
                && utilsService.detientUnePermission(Permissions.EVALUER_BUDGET_EXECUTION);
        EvaluationEntity r = evaluationRepository.findByExerciceId(exercice.getId()).orElse(null);
        if (r == null) {
            return new EvaluationOutput(exercice.getAnnee(), null, null, null, List.of(), null, null, null, null, evalue,
                    false);
        }
        NomsActeurs noms = circuit.noms(Stream.concat(Stream.of(r.getGenereePar(), r.getDeposeePar()),
                r.getAnalyses().stream().map(AnalyseProgramme::getRedigeePar)));
        return new EvaluationOutput(exercice.getAnnee(), r.getEtat(), r.getContenu() == null
                ? calculer(evalue(exercice.getAnnee())) : lire(r.getContenu()), r.getSynthese(), r.getAnalyses().stream()
                .map(a -> new EvaluationOutput.AnalyseOutput(a.getProgrammeId(), a.getAnalyse(),
                        noms.de(a.getRedigeePar()), a.getRedigeeLe())).toList(), noms.de(r.getGenereePar()),
                r.getGenereeLe(), noms.de(r.getDeposeePar()), r.getDeposeeLe(), false,
                evalue && r.getEtat() == EtatDossier.BROUILLON);
    }

    private static <T> Colonne<T> taux(String libelle, Function<T, Object> valeur) {
        return new Colonne<>(new ColonneExport(libelle, NatureColonne.TAUX, 10), valeur);
    }

    private static String nombre(BigDecimal valeur, String unite) {
        return valeur == null ? "" : valeur.stripTrailingZeros().toPlainString() + " " + unite;
    }

    private static String ecrire(ContenuEvaluation contenu) {
        try {
            return JSON.writeValueAsString(contenu);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Rapport d'évaluation non écrit", e);
        }
    }

    private static ContenuEvaluation lire(String contenu) {
        try {
            return JSON.readValue(contenu, ContenuEvaluation.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Rapport d'évaluation illisible", e);
        }
    }

    private String moi() {
        return utilsService.getCurrentUserData().userId();
    }
}
