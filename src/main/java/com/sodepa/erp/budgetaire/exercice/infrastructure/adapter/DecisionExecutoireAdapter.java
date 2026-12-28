package com.sodepa.erp.budgetaire.exercice.infrastructure.adapter;

import com.sodepa.erp.budgetaire.campagne.application.ActeurCampagne;
import com.sodepa.erp.budgetaire.campagne.application.EtapeCampagne;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.ChronogrammeCampagne;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.DestinatairesCampagne;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.execution.application.ExecutionBudgetaire;
import com.sodepa.erp.budgetaire.execution.application.inputs.Imputation;
import com.sodepa.erp.budgetaire.execution.application.inputs.OperationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PieceOrigine;
import com.sodepa.erp.budgetaire.execution.application.outputs.ResultatOperation;
import com.sodepa.erp.budgetaire.exercice.application.inputs.RendreExecutoireInput;
import com.sodepa.erp.budgetaire.exercice.application.outputs.BudgetExecutoireOutput;
import com.sodepa.erp.budgetaire.exercice.application.outputs.ExerciceBudgetaireOutput;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.ligne.infrastructure.entities.LigneBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.ged.application.GedService;
import com.sodepa.erp.ged.infrastructure.entities.DocumentGedEntity;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.fcfa;

/**
 * Décision exécutoire du budget (US-BUD-103, RG-BUD-002, RG-BUD-038) : le
 * Directeur Général rend exécutoire le budget approuvé par le Conseil
 * d'Administration, et les crédits de ses lignes s'ouvrent à la date de sa
 * décision.
 *
 * <p>
 * <strong>Sans maker-checker</strong>, par choix du métier : la décision est
 * l'acte du DG, déjà signé sur papier, et c'est lui qui l'enregistre. Le
 * contrôle de second regard porte sur l'habilitation
 * {@link Permissions#RENDRE_EXECUTOIRE_BUDGET_EXERCICE}, à ne donner qu'à
 * son profil. L'auteur et l'instant de l'enregistrement restent sur
 * l'exercice.
 * </p>
 *
 * <p>
 * Tout se fait dans une seule transaction : l'exercice passe exécutoire, puis
 * le journal (US-BUD-113) reçoit l'ouverture de chaque ligne à crédit non
 * nul. {@link ExecutionBudgetaire#ouvrir} rejoint cette transaction : toutes
 * les lignes s'ouvrent avec l'exercice, ou rien ne change. Seul le fichier
 * déposé dans le stockage de la GED survit à un échec, sans fiche qui le
 * cite.
 * </p>
 *
 * <p>
 * Sans version budgétaire (US-BUD-111 à venir), « une seule version
 * exécutoire » (RG-BUD-033) revient à refuser un exercice déjà exécutoire.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DecisionExecutoireAdapter {

    /** Catégorie GED de la décision exécutoire. */
    static final String CATEGORIE_DECISION = "DECISION_EXECUTOIRE";

    /** Module et type de pièce que l'historique d'une ligne cite pour l'ouverture (US-BUD-114). */
    static final String MODULE_PIECE = "BUDGET";
    static final String TYPE_PIECE = "DECISION_EXECUTOIRE";

    /** Nombre de lignes fautives citées dans un refus : au-delà, le compte suffit. */
    static final int LIGNES_CITEES_MAX = 20;

    private final ExerciceBudgetaireRepository exerciceRepository;
    private final LigneBudgetaireRepository ligneRepository;
    private final GedService ged;
    private final CircuitReferentielBudgetaire circuit;
    private final ExecutionBudgetaire execution;
    private final ChronogrammeCampagne chronogramme;
    private final DestinatairesCampagne destinataires;
    private final UtilsService utilsService;
    private final Clock horloge;

    /** Clé d'idempotence de l'ouverture : une seule par exercice. */
    static String cleOuverture(ExerciceBudgetaireEntity exercice) {
        return "budget-executoire-" + exercice.getId();
    }

    /**
     * Rend le budget exécutoire et ouvre ses crédits.
     *
     * <p>
     * Tout ce qui peut refuser la décision est contrôlé avant l'archivage du
     * document : une pièce archivée ne s'efface pas avant la fin de sa durée
     * de conservation.
     * </p>
     */
    @Transactional
    public BudgetExecutoireOutput rendreExecutoire(RendreExecutoireInput input) {
        utilsService.hasPermission(Permissions.RENDRE_EXECUTOIRE_BUDGET_EXERCICE);

        String reference = ActeSigne.DECISION_EXECUTOIRE.controler(input.reference(), input.dateDecision(),
                input.document());
        ExerciceBudgetaireEntity exercice = exerciceRepository.findByAnnee(input.annee())
                .orElseThrow(() -> new RessourceIntrouvableException("L'exercice " + input.annee() + " n'existe pas."));
        controlerEtat(exercice);
        controlerDate(input.dateDecision(), exercice);
        circuit.refuserSiDemandeEnAttente(MakerCheckerEntityName.BUDGET_EXERCICE, exercice.getId(),
                "EXERCICE_DEMANDE_EN_ATTENTE",
                "Une demande sur l'exercice " + exercice.getAnnee() + " attend sa validation : tranchez-la d'abord.");
        controlerDimensions(exercice);
        List<LigneBudgetaireEntity> lignes = lignesAOuvrir(exercice);

        DocumentGedEntity document = ged.archiverPieceMetier(input.document(), ActeSigne.EXTENSION, ExerciceBudgetaireAdapter.TYPE_GED,
                exercice.getId(), CATEGORIE_DECISION,
                "Décision n° " + reference + " du Directeur Général du "
                        + ExerciceBudgetaireAdapter.DATE_FR.format(input.dateDecision())
                        + " rendant exécutoire le budget " + exercice.getAnnee(),
                "budget " + exercice.getAnnee() + ";décision exécutoire;" + reference,
                ExerciceBudgetaireAdapter.CONSERVATION_RESOLUTION_ANNEES);

        exercice.setEtat(EtatExercice.EXECUTOIRE);
        exercice.setDecisionExecutoireReference(reference);
        exercice.setDecisionExecutoireDate(input.dateDecision());
        exercice.setDecisionExecutoireDocumentId(document.getId());
        exercice.setDecisionExecutoireFichier(document.getNomFichier());
        exercice.setRenduExecutoirePar(utilsService.getCurrentUserData().userId());
        exercice.setRenduExecutoireLe(horloge.instant());
        try {
            // Écriture immédiate : l'ouverture relit l'exercice et exige qu'il
            // soit exécutoire ; une décision concurrente échoue ici, sur la version.
            exerciceRepository.saveAndFlush(exercice);
        } catch (OptimisticLockingFailureException e) {
            throw new ConflitMetierException("EXERCICE_MODIFIE_ENTRE_TEMPS",
                    "L'exercice " + exercice.getAnnee() + " vient de changer : rechargez-le.");
        }

        long creditOuvert = lignes.stream().mapToLong(LigneBudgetaireEntity::getCreditInitial).sum();
        ResultatOperation ouverture = execution.ouvrir(new OperationInput(cleOuverture(exercice),
                new PieceOrigine(MODULE_PIECE, TYPE_PIECE, reference), input.dateDecision(),
                lignes.stream().map(l -> new Imputation(l.getId(), l.getCreditInitial())).toList()))
                .exigerAcceptee();
        exercice.setOperationOuvertureId(ouverture.operationId());

        transmettre(exercice, creditOuvert);

        log.info("Budget {} rendu exécutoire : décision {} du {}, {} ligne(s) ouverte(s) pour {} FCFA (opération {}).",
                exercice.getAnnee(), reference, input.dateDecision(), lignes.size(), creditOuvert,
                ouverture.operationId());
        return new BudgetExecutoireOutput(ExerciceBudgetaireOutput.depuis(exercice,
                circuit.noms(ExerciceBudgetaireAdapter.acteurs(exercice))), lignes.size(), creditOuvert);
    }

    /** Le budget exécutoire va aux chefs de programme et au Service du Budget ([PB] § 4.2, étape 23). */
    private void transmettre(ExerciceBudgetaireEntity exercice, long creditOuvert) {
        chronogramme.faite(exercice.getId(), EtapeCampagne.DECISION_EXECUTOIRE);
        Stream.of(ActeurCampagne.CHEFS_DE_PROGRAMME, ActeurCampagne.SERVICE_DU_BUDGET).forEach(a ->
                destinataires.prevenir(a, exercice.getId(), utilsService.getCurrentUserData().userId(),
                        "Budget " + exercice.getAnnee() + " exécutoire", "Le budget " + exercice.getAnnee()
                                + " est exécutoire : " + fcfa(creditOuvert) + " de crédits sont ouverts."));
        chronogramme.faite(exercice.getId(), EtapeCampagne.TRANSMISSION);
    }

    /**
     * Seul un budget approuvé par le CA devient exécutoire ; un budget déjà
     * exécutoire ne le redevient pas (RG-BUD-033) : il se rectifie par une
     * réallocation.
     */
    private static void controlerEtat(ExerciceBudgetaireEntity exercice) {
        int annee = exercice.getAnnee();
        switch (exercice.getEtat()) {
            case APPROUVE_CA -> {
            }
            case EN_PREPARATION -> throw new ConflitMetierException("BUDGET_PAS_APPROUVE",
                    "Le budget " + annee + " n'est pas encore approuvé par le Conseil d'Administration.");
            case EXECUTOIRE -> throw new ConflitMetierException("BUDGET_DEJA_EXECUTOIRE",
                    "Le budget " + annee + " est déjà exécutoire : il ne se modifie plus que par une rectification.");
            case CLOS -> throw new ConflitMetierException("EXERCICE_CLOS", "L'exercice " + annee + " est clos.");
        }
    }

    /**
     * La décision est un acte passé, postérieur à la résolution du CA, et
     * ouvre des crédits de l'exercice : elle date au plus tôt de l'exercice
     * précédent (le budget N se rend exécutoire en décembre N-1), au plus
     * tard de son dernier jour.
     */
    private void controlerDate(LocalDate date, ExerciceBudgetaireEntity exercice) {
        if (date.isAfter(LocalDate.now(horloge))) {
            throw new RequeteInvalideException("DECISION_DATE_FUTURE",
                    "La date de la décision ne peut pas être postérieure à aujourd'hui.");
        }
        if (exercice.getResolutionCaDate() != null && date.isBefore(exercice.getResolutionCaDate())) {
            throw new RequeteInvalideException("DECISION_AVANT_RESOLUTION",
                    "La décision exécutoire ne peut pas précéder la résolution du CA du "
                            + ExerciceBudgetaireAdapter.DATE_FR.format(exercice.getResolutionCaDate()) + ".",
                    Map.of("dateResolution", exercice.getResolutionCaDate().toString()));
        }
        if (date.getYear() < exercice.getAnnee() - 1 || date.isAfter(exercice.getDateFin())) {
            throw new RequeteInvalideException("DECISION_DATE_HORS_PERIODE",
                    "Une décision rendant exécutoire le budget " + exercice.getAnnee() + " date de "
                            + (exercice.getAnnee() - 1) + " ou de " + exercice.getAnnee() + ".");
        }
    }

    /**
     * Une ligne dont la structure, l'élément, la nature ou la source a été
     * désactivé n'ouvre pas de crédit : on ne pourrait plus y imputer. Rien ne
     * l'empêchait en préparation ; il faut réactiver la dimension ou corriger
     * le budget (rectification à venir).
     */
    private void controlerDimensions(ExerciceBudgetaireEntity exercice) {
        List<Object[]> fautives = ligneRepository.dimensionsInactives(exercice.getId());
        if (fautives.isEmpty()) {
            return;
        }
        List<String> citees = new ArrayList<>();
        for (Object[] rang : fautives.subList(0, Math.min(fautives.size(), LIGNES_CITEES_MAX))) {
            citees.add(rang[0] + " × " + rang[1] + " × " + rang[2] + " : " + inactives(rang));
        }
        throw new ConflitMetierException("DIMENSIONS_INACTIVES",
                fautives.size() + " ligne(s) du budget " + exercice.getAnnee()
                        + " citent une dimension désactivée : réactivez-la avant de rendre le budget exécutoire.",
                Map.of("nombreLignes", fautives.size(), "lignes", citees));
    }

    private static String inactives(Object[] rang) {
        List<String> noms = new ArrayList<>();
        if (Boolean.FALSE.equals(rang[3])) {
            noms.add("structure");
        }
        if (Boolean.FALSE.equals(rang[4])) {
            noms.add("élément");
        }
        if (Boolean.FALSE.equals(rang[5])) {
            noms.add("nature");
        }
        if (Boolean.FALSE.equals(rang[6])) {
            noms.add("source");
        }
        return (noms.size() > 1 ? "dimensions désactivées : " : "dimension désactivée : ") + String.join(", ", noms);
    }

    /** Lignes à crédit non nul ; un budget sans aucun crédit n'a rien à ouvrir. */
    private List<LigneBudgetaireEntity> lignesAOuvrir(ExerciceBudgetaireEntity exercice) {
        List<LigneBudgetaireEntity> lignes =
                ligneRepository.findByExerciceIdAndCreditInitialGreaterThanOrderById(exercice.getId(), 0L);
        if (lignes.isEmpty()) {
            throw new ConflitMetierException("BUDGET_SANS_CREDIT",
                    "Aucune ligne du budget " + exercice.getAnnee() + " ne porte de crédit : il n'y a rien à ouvrir.");
        }
        return lignes;
    }
}
