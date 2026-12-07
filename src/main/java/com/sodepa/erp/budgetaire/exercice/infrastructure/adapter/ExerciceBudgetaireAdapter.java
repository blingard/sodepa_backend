package com.sodepa.erp.budgetaire.exercice.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.DemandeBudgetaireOutput;
import com.sodepa.erp.budgetaire.commun.OperationReferentiel;
import com.sodepa.erp.budgetaire.commun.ProjectionDemande;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.exercice.application.inputs.ApprouverExerciceInput;
import com.sodepa.erp.budgetaire.exercice.application.inputs.CreerExerciceInput;
import com.sodepa.erp.budgetaire.exercice.application.inputs.DeciderDemandeExerciceInput;
import com.sodepa.erp.budgetaire.exercice.application.inputs.DocumentExerciceInput;
import com.sodepa.erp.budgetaire.exercice.application.outputs.ExerciceBudgetaireOutput;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.event.ApprobationCaEvent;
import com.sodepa.erp.budgetaire.exercice.infrastructure.event.CreationExerciceEvent;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.ged.application.GedService;
import com.sodepa.erp.ged.infrastructure.entities.DocumentGedEntity;
import com.sodepa.erp.ged.infrastructure.repo.DocumentGedRepository;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.Year;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Règles de l'exercice budgétaire : droits, doublons, maker-checker
 * (US-BUD-101), approbation du budget par le Conseil d'Administration
 * (US-BUD-102).
 *
 * <p>
 * Un exercice n'existe qu'après validation par un second utilisateur. La
 * demande ne porte que l'année : les dates (1er janvier – 31 décembre) et
 * l'état initial sont fixés ici, jamais reçus du client.
 * </p>
 *
 * <p>
 * L'identifiant d'un exercice dérive de son année ({@link #identifiantPour}).
 * Deux demandes pour la même année portent donc sur la même entité, ce qui
 * permet de repérer une demande concurrente déjà en attente, et la clé
 * primaire comme la contrainte d'unicité sur l'année empêchent d'en créer deux.
 * </p>
 *
 * <p>
 * Une demande sur un exercice existant est une transition d'état : sa charge
 * dit laquelle ({@link ApprobationCaEvent#estApprobation}). La création n'en
 * porte pas, sa charge ne contenant que l'année.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ExerciceBudgetaireAdapter {

    /** Plus ancien exercice accepté : en deçà, c'est une faute de frappe. */
    static final int PREMIERE_ANNEE = 2000;

    /** Type sous lequel les pièces d'un exercice sont rattachées dans la GED. */
    static final String TYPE_GED = "BUDGET_EXERCICE";

    /** Catégorie GED de la résolution du CA. */
    static final String CATEGORIE_RESOLUTION = "RESOLUTION_CA";

    /**
     * Durée de conservation de la résolution, en années. Provisoire : la
     * durée légale des pièces budgétaires reste à confirmer par la SODEPA ;
     * dix ans est celle des pièces comptables (OHADA).
     */
    static final int CONSERVATION_RESOLUTION_ANNEES = 10;

    /** Taille maximale d'une résolution : un scan de quelques pages. */
    static final long TAILLE_MAX_RESOLUTION = 10L * 1024 * 1024;

    /** Longueur maximale du numéro de résolution (colonne {@code resolution_ca_reference}). */
    static final int REFERENCE_MAX = 50;

    private static final byte[] SIGNATURE_PDF = "%PDF-".getBytes(StandardCharsets.US_ASCII);
    private static final DateTimeFormatter DATE_FR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ExerciceBudgetaireRepository exerciceRepository;
    private final LigneBudgetaireRepository ligneRepository;
    private final DocumentGedRepository documentRepository;
    private final GedService ged;
    private final CircuitReferentielBudgetaire circuit;
    private final UtilsService utilsService;
    private final Clock horloge;

    /**
     * Identifiant d'un exercice, déduit de son année.
     *
     * <p>Stable d'une demande à l'autre : c'est ce qui relie une nouvelle
     * demande à celles déjà en attente pour la même année.</p>
     */
    public static UUID identifiantPour(int annee) {
        return UUID.nameUUIDFromBytes(("sodepa-budget-exercice-" + annee).getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Soumet la création d'un exercice au maker-checker.
     *
     * <p>
     * Refuse d'emblée ce que la validation refuserait : un exercice existant,
     * ou une demande déjà en attente pour la même année. Sans ce second
     * contrôle, deux chefs du budget pouvaient déposer chacun leur demande et
     * le validateur découvrir le doublon trop tard.
     * </p>
     */
    @Transactional
    public SubmissionOutput initCreer(CreerExerciceInput input) {
        utilsService.hasPermission(Permissions.INIT_CREATE_BUDGET_EXERCICE);

        int annee = anneeValide(input.annee());
        if (exerciceRepository.existsByAnnee(annee)) {
            throw exerciceExistant(annee);
        }

        UUID exerciceId = identifiantPour(annee);
        circuit.refuserSiDemandeEnAttente(MakerCheckerEntityName.BUDGET_EXERCICE, exerciceId,
                "EXERCICE_DEMANDE_EN_ATTENTE",
                "Une demande de création de l'exercice " + annee + " attend déjà sa validation.");

        UUID demandeId = circuit.soumettre(MakerCheckerEntityName.BUDGET_EXERCICE, exerciceId,
                new CreationExerciceEvent(annee).versCharge(), MakerCheckerOperationType.CREATE);
        log.info("Création de l'exercice budgétaire {} soumise (demande {}).", annee, demandeId);
        return new SubmissionOutput(demandeId, exerciceId);
    }

    /**
     * Tranche une demande portant sur un exercice.
     *
     * <p>
     * La demande est relue directement en base : l'auteur doit être comparé à
     * l'identifiant enregistré, pas à sa projection, qui invente un identifiant
     * quand l'utilisateur n'est pas retrouvé et laisserait passer l'auteur.
     * </p>
     */
    @Transactional
    public void decider(DeciderDemandeExerciceInput input) {
        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_BUDGET_EXERCICE);

        CircuitReferentielBudgetaire.DecisionOuverte decision = circuit.ouvrirDecision(
                MakerCheckerEntityName.BUDGET_EXERCICE, input.requestId(), input.decision(), input.notes(),
                "Aucune demande sur un exercice budgétaire ne porte cet identifiant.");
        if (decision.acceptee()) {
            if (ApprobationCaEvent.estApprobation(decision.demande().getPayload())) {
                approuver(decision.demande(), decision.validateur());
            } else {
                creer(decision.demande(), decision.validateur());
            }
        }
        circuit.cloturer(decision, input.notes());
    }

    /**
     * Soumet l'approbation du budget par le Conseil d'Administration
     * (US-BUD-102, RG-BUD-002).
     *
     * <p>
     * La résolution signée est archivée dans la GED dès la soumission, liée à
     * l'exercice : le validateur doit pouvoir la lire avant de trancher. Un
     * rejet l'y laisse, une pièce archivée ne s'effaçant pas avant la fin de sa
     * durée de conservation ; une nouvelle soumission en archive une autre.
     * Tout ce qui peut refuser la demande est donc contrôlé avant l'archivage.
     * </p>
     *
     * <p>
     * Sans version budgétaire (US-BUD-111 à venir), l'approbation porte sur
     * l'exercice et fige ses lignes ; elles le sont dès la soumission
     * (voir {@code LigneBudgetaireAdapter}).
     * </p>
     */
    @Transactional
    public SubmissionOutput initApprouver(ApprouverExerciceInput input) {
        utilsService.hasPermission(Permissions.INIT_APPROUVER_BUDGET_EXERCICE);

        String reference = controlerResolution(input);
        ExerciceBudgetaireEntity exercice = trouver(input.annee());
        controlerDateResolution(input.dateResolution(), exercice.getAnnee());
        controlerApprobation(exercice);
        circuit.refuserSiDemandeEnAttente(MakerCheckerEntityName.BUDGET_EXERCICE, exercice.getId(),
                "EXERCICE_DEMANDE_EN_ATTENTE",
                "L'approbation du budget " + exercice.getAnnee() + " attend déjà sa validation.");

        DocumentGedEntity document = ged.archiverPieceMetier(input.document(), TYPE_GED, exercice.getId(),
                CATEGORIE_RESOLUTION,
                "Résolution n° " + reference + " du Conseil d'Administration du "
                        + DATE_FR.format(input.dateResolution()) + " approuvant le budget " + exercice.getAnnee(),
                "budget " + exercice.getAnnee() + ";résolution CA;" + reference,
                CONSERVATION_RESOLUTION_ANNEES);

        ApprobationCaEvent charge = new ApprobationCaEvent(reference, input.dateResolution(), document.getId(),
                document.getNomFichier());
        UUID demandeId = circuit.soumettre(MakerCheckerEntityName.BUDGET_EXERCICE, exercice.getId(),
                charge.versCharge(), OperationReferentiel.APPROUVER.typeMakerChecker());
        log.info("Approbation du budget {} soumise : résolution {} du {}, document GED {} (demande {}).",
                exercice.getAnnee(), reference, input.dateResolution(), document.getId(), demandeId);
        return new SubmissionOutput(demandeId, exercice.getId());
    }

    /**
     * Une pièce de l'exercice, telle qu'archivée dans la GED : la résolution
     * en vigueur, ou celle d'une demande en attente que le validateur ouvre.
     *
     * <p>
     * Seules les pièces liées à cet exercice se lisent ici : lire l'exercice
     * ne donne pas accès au reste de la GED.
     * </p>
     */
    @Transactional(readOnly = true)
    public FichierExport document(DocumentExerciceInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_EXERCICE_INFO);

        ExerciceBudgetaireEntity exercice = trouver(input.annee());
        DocumentGedEntity document = documentRepository.findById(input.documentId())
                .filter(d -> TYPE_GED.equals(d.getTypeEntite()) && exercice.getId().equals(d.getEntiteId()))
                .orElseThrow(() -> new RessourceIntrouvableException(
                        "Ce document n'est pas une pièce de l'exercice " + exercice.getAnnee() + "."));
        byte[] contenu = ged.lireContenu(document);
        return new FichierExport(document.getNomFichier(), typeMime(contenu), contenu);
    }

    /**
     * Type déduit du contenu, pas de celui déclaré par le navigateur à
     * l'archivage : un type choisi par l'auteur de la pièce ne doit pas
     * décider de la manière dont le navigateur du lecteur l'ouvre.
     */
    private static String typeMime(byte[] contenu) {
        boolean pdf = contenu.length >= SIGNATURE_PDF.length
                && Arrays.equals(Arrays.copyOf(contenu, SIGNATURE_PDF.length), SIGNATURE_PDF);
        return pdf ? "application/pdf" : "application/octet-stream";
    }

    /** Liste des exercices, du plus récent au plus ancien. */
    @Transactional(readOnly = true)
    public PageRecord<ExerciceBudgetaireOutput> lister(Pageable pageable) {
        utilsService.hasPermission(Permissions.GET_BUDGET_EXERCICE_INFO);

        Pageable parAnnee = CircuitReferentielBudgetaire.page(pageable, Sort.by(Sort.Direction.DESC, "annee"));
        return CircuitReferentielBudgetaire.versPageRecord(
                exerciceRepository.findAll(parAnnee).map(ExerciceBudgetaireOutput::depuis));
    }

    /** Un exercice, désigné par son année. */
    @Transactional(readOnly = true)
    public ExerciceBudgetaireOutput consulter(int annee) {
        utilsService.hasPermission(Permissions.GET_BUDGET_EXERCICE_INFO);

        return ExerciceBudgetaireOutput.depuis(trouver(annee));
    }

    /**
     * Demandes en attente que l'appelant peut trancher, avec l'exercice proposé.
     *
     * <p>Les siennes sont écartées : il ne pourrait que se les voir refuser.</p>
     */
    @Transactional(readOnly = true)
    public PageRecord<DemandeBudgetaireOutput<ExerciceBudgetaireOutput>> demandesEnAttente(Pageable pageable) {
        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_BUDGET_EXERCICE);

        return circuit.demandesEnAttente(MakerCheckerEntityName.BUDGET_EXERCICE, pageable, this::projeter);
    }

    /**
     * Ce que la demande produirait : l'exercice qui naîtra, ou l'exercice
     * approuvé, à côté de l'exercice en vigueur. La copie évite de toucher à
     * l'entité gérée.
     */
    private ProjectionDemande<ExerciceBudgetaireOutput> projeter(MakerCheckerRequestEntity demande) {
        if (ApprobationCaEvent.estApprobation(demande.getPayload())) {
            ExerciceBudgetaireEntity actuel = exerciceRepository.findById(UUID.fromString(demande.getEntityPk()))
                    .orElseThrow(() -> exerciceDisparu(demande));
            ExerciceBudgetaireEntity approuve = actuel.toBuilder().build();
            reporterApprobation(approuve, demande, ApprobationCaEvent.depuisCharge(demande.getPayload()));
            return new ProjectionDemande<>(OperationReferentiel.APPROUVER, null,
                    ExerciceBudgetaireOutput.depuis(approuve), ExerciceBudgetaireOutput.depuis(actuel));
        }
        int annee = CreationExerciceEvent.depuisCharge(demande.getPayload()).annee();
        return ProjectionDemande.creation(ExerciceBudgetaireOutput.depuis(nouvelExercice(demande, annee)));
    }

    // ─── Règles internes ────────────────────────────────────────────────────

    private void creer(MakerCheckerRequestEntity demande, String validateur) {
        int annee = CreationExerciceEvent.depuisCharge(demande.getPayload()).annee();
        if (exerciceRepository.existsByAnnee(annee)) {
            throw exerciceExistant(annee);
        }

        ExerciceBudgetaireEntity exercice = nouvelExercice(demande, annee);
        exercice.setValidePar(validateur);
        exercice.setValideLe(horloge.instant());
        try {
            // Écriture immédiate : une validation concurrente de la même année
            // échoue ici, sur la contrainte d'unicité, et non au commit en 500.
            exerciceRepository.saveAndFlush(exercice);
        } catch (DataIntegrityViolationException e) {
            throw exerciceExistant(annee);
        }
        log.info("Exercice budgétaire {} créé à l'état {} (demande {}).", annee, exercice.getEtat(), demande.getId());
    }

    /**
     * Applique une approbation validée. Les règles sont rejouées : l'exercice
     * a pu changer d'état, ou perdre ses lignes, depuis la soumission.
     */
    private void approuver(MakerCheckerRequestEntity demande, String validateur) {
        ExerciceBudgetaireEntity exercice = exerciceRepository.findById(UUID.fromString(demande.getEntityPk()))
                .orElseThrow(() -> exerciceDisparu(demande));
        controlerApprobation(exercice);

        reporterApprobation(exercice, demande, ApprobationCaEvent.depuisCharge(demande.getPayload()));
        exercice.setApprobationValideePar(validateur);
        exercice.setApprobationValideeLe(horloge.instant());
        try {
            exerciceRepository.saveAndFlush(exercice);
        } catch (OptimisticLockingFailureException e) {
            throw new ConflitMetierException("EXERCICE_MODIFIE_ENTRE_TEMPS",
                    "L'exercice " + exercice.getAnnee() + " vient de changer : rechargez-le avant de décider.");
        }
        log.info("Budget {} approuvé par le CA : résolution {} (demande {}).", exercice.getAnnee(),
                exercice.getResolutionCaReference(), demande.getId());
    }

    /** Reporte la résolution sur l'exercice ; partagé par l'application et l'aperçu. */
    private static void reporterApprobation(ExerciceBudgetaireEntity exercice, MakerCheckerRequestEntity demande,
                                            ApprobationCaEvent charge) {
        exercice.setEtat(EtatExercice.APPROUVE_CA);
        exercice.setResolutionCaReference(charge.reference());
        exercice.setResolutionCaDate(charge.date());
        exercice.setResolutionCaDocumentId(charge.documentId());
        exercice.setResolutionCaFichier(charge.fichier());
        exercice.setDemandeApprobationId(demande.getId());
        exercice.setApprobationSoumisePar(demande.getMakerId());
        exercice.setApprobationSoumiseLe(demande.getCreatedAt());
    }

    /**
     * Ce qui doit tenir à la soumission comme à la validation : l'exercice est
     * en préparation, et son budget n'est pas vide (« une version budgétaire
     * chargée », dit la story ; sans version, au moins une ligne).
     */
    private void controlerApprobation(ExerciceBudgetaireEntity exercice) {
        if (exercice.getEtat() != EtatExercice.EN_PREPARATION) {
            throw new ConflitMetierException("EXERCICE_PAS_EN_PREPARATION", switch (exercice.getEtat()) {
                case APPROUVE_CA -> "Le budget " + exercice.getAnnee()
                        + " est déjà approuvé par le Conseil d'Administration.";
                case EXECUTOIRE -> "Le budget " + exercice.getAnnee() + " est déjà exécutoire.";
                default -> "L'exercice " + exercice.getAnnee() + " est clos.";
            });
        }
        if (!ligneRepository.existsByExerciceId(exercice.getId())) {
            throw new ConflitMetierException("BUDGET_SANS_LIGNE",
                    "Le budget " + exercice.getAnnee() + " n'a aucune ligne : chargez-le avant d'enregistrer"
                            + " son approbation.");
        }
    }

    /**
     * Contrôle la saisie : numéro, date et document sont obligatoires, et les
     * manquants sont tous signalés d'un coup, sous {@code details.champsManquants}.
     * Le document doit être un PDF de taille raisonnable. Rend le numéro, sans
     * espaces autour.
     */
    private static String controlerResolution(ApprouverExerciceInput input) {
        String reference = input.reference() == null ? "" : input.reference().strip();
        MultipartFile document = input.document();
        List<String> manquants = new ArrayList<>();
        if (reference.isEmpty()) {
            manquants.add("reference");
        }
        if (input.dateResolution() == null) {
            manquants.add("dateResolution");
        }
        if (document == null || document.isEmpty()) {
            manquants.add("document");
        }
        if (!manquants.isEmpty()) {
            throw new RequeteInvalideException("RESOLUTION_INCOMPLETE",
                    "Indiquez le numéro de la résolution du CA, sa date et joignez le document signé.",
                    Map.of("champsManquants", manquants));
        }
        if (reference.length() > REFERENCE_MAX) {
            throw new RequeteInvalideException("RESOLUTION_REFERENCE_TROP_LONGUE",
                    "Le numéro de la résolution ne dépasse pas " + REFERENCE_MAX + " caractères.");
        }
        if (document.getSize() > TAILLE_MAX_RESOLUTION) {
            throw new RequeteInvalideException("RESOLUTION_TROP_VOLUMINEUSE",
                    "La résolution dépasse " + TAILLE_MAX_RESOLUTION / (1024 * 1024) + " Mo.");
        }
        if (!estUnPdf(document)) {
            throw new RequeteInvalideException("RESOLUTION_PAS_PDF", "Joignez la résolution signée au format PDF.");
        }
        return reference;
    }

    /**
     * La résolution est un acte passé, et le budget N s'approuve au plus tôt
     * pendant l'exercice N-1, au plus tard pendant l'exercice N.
     */
    private void controlerDateResolution(LocalDate date, int annee) {
        if (date.isAfter(LocalDate.now(horloge))) {
            throw new RequeteInvalideException("RESOLUTION_DATE_FUTURE",
                    "La date de la résolution ne peut pas être postérieure à aujourd'hui.");
        }
        if (date.getYear() < annee - 1 || date.getYear() > annee) {
            throw new RequeteInvalideException("RESOLUTION_DATE_HORS_PERIODE",
                    "Une résolution approuvant le budget " + annee + " date de " + (annee - 1) + " ou de "
                            + annee + ".");
        }
    }

    /** Lu dans le contenu, pas dans le type déclaré par le navigateur. */
    private static boolean estUnPdf(MultipartFile document) {
        try (InputStream flux = document.getInputStream()) {
            return Arrays.equals(flux.readNBytes(SIGNATURE_PDF.length), SIGNATURE_PDF);
        } catch (IOException e) {
            return false;
        }
    }

    private ExerciceBudgetaireEntity trouver(int annee) {
        return exerciceRepository.findByAnnee(annee)
                .orElseThrow(() -> new RessourceIntrouvableException("L'exercice " + annee + " n'existe pas."));
    }

    private static ConflitMetierException exerciceDisparu(MakerCheckerRequestEntity demande) {
        return new ConflitMetierException("EXERCICE_INTROUVABLE",
                "L'exercice visé par la demande " + demande.getId() + " n'existe plus.");
    }

    /**
     * L'exercice que crée la demande, avant validation : dates et état initial
     * sont fixés ici. Sert à la création et à l'aperçu du valideur, qui voit
     * ainsi exactement ce qui naîtra.
     */
    private static ExerciceBudgetaireEntity nouvelExercice(MakerCheckerRequestEntity demande, int annee) {
        return ExerciceBudgetaireEntity.builder()
                .id(UUID.fromString(demande.getEntityPk()))
                .annee(annee)
                .etat(EtatExercice.EN_PREPARATION)
                .dateDebut(LocalDate.of(annee, 1, 1))
                .dateFin(LocalDate.of(annee, 12, 31))
                .demandeCreationId(demande.getId())
                .creePar(demande.getMakerId())
                .creeLe(demande.getCreatedAt())
                .build();
    }

    /**
     * Contrôle l'année demandée.
     *
     * <p>
     * Au plus l'exercice suivant : la procédure prépare le budget N+1 pendant
     * l'exercice N, jamais au-delà. Une année plus lointaine est presque
     * toujours une faute de frappe (2207 pour 2027), et un exercice créé ne se
     * supprime pas.
     * </p>
     */
    private int anneeValide(Integer annee) {
        if (annee == null) {
            throw new RequeteInvalideException("ANNEE_OBLIGATOIRE", "Indiquez l'année de l'exercice.");
        }
        int anneeMax = Year.now(horloge).getValue() + 1;
        if (annee < PREMIERE_ANNEE || annee > anneeMax) {
            throw new RequeteInvalideException("ANNEE_HORS_BORNES",
                    "L'année de l'exercice doit être comprise entre " + PREMIERE_ANNEE + " et " + anneeMax
                            + " : seul l'exercice suivant se prépare à l'avance.");
        }
        return annee;
    }

    private static ConflitMetierException exerciceExistant(int annee) {
        return new ConflitMetierException("EXERCICE_EXISTANT", "L'exercice " + annee + " existe déjà");
    }

}
