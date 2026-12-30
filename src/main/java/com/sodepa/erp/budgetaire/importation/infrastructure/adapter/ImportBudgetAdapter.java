package com.sodepa.erp.budgetaire.importation.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.DeciderDemandeInput;
import com.sodepa.erp.budgetaire.commun.DemandeBudgetaireOutput;
import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.commun.OperationReferentiel;
import com.sodepa.erp.budgetaire.commun.ProjectionDemande;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.commun.perimetre.Perimetre;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.importation.application.controle.LigneBudget;
import com.sodepa.erp.budgetaire.importation.application.controle.LigneBudgetBrute;
import com.sodepa.erp.budgetaire.importation.application.controle.RapportBudget;
import com.sodepa.erp.budgetaire.importation.application.inputs.ImporterBudgetInput;
import com.sodepa.erp.budgetaire.importation.application.inputs.LignesVersionBudgetInput;
import com.sodepa.erp.budgetaire.importation.application.inputs.ListerVersionsBudgetInput;
import com.sodepa.erp.budgetaire.importation.application.lecture.LecteurBudget;
import com.sodepa.erp.budgetaire.importation.application.outputs.LigneVersionBudgetOutput;
import com.sodepa.erp.budgetaire.importation.application.outputs.RapportBudgetOutput;
import com.sodepa.erp.budgetaire.importation.application.outputs.VersionBudgetOutput;
import com.sodepa.erp.budgetaire.importation.infrastructure.entities.EtatVersionBudget;
import com.sodepa.erp.budgetaire.importation.infrastructure.entities.VersionBudgetEntity;
import com.sodepa.erp.budgetaire.importation.infrastructure.entities.VersionBudgetLigneEntity;
import com.sodepa.erp.budgetaire.importation.infrastructure.event.ImportBudgetEvent;
import com.sodepa.erp.budgetaire.importation.infrastructure.lecture.ModeleBudgetExcel;
import com.sodepa.erp.budgetaire.importation.infrastructure.repo.VersionBudgetLigneRepository;
import com.sodepa.erp.budgetaire.importation.infrastructure.repo.VersionBudgetRepository;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.budgetaire.ligne.infrastructure.entities.LigneBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;
import com.sodepa.erp.ged.application.GedService;
import com.sodepa.erp.ged.infrastructure.entities.DocumentGedEntity;
import com.sodepa.erp.ged.infrastructure.repo.DocumentGedRepository;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Import du budget préparé hors de l'ERP (US-BUD-111, F-BUD-027).
 *
 * <p>
 * Le chef du budget télécharge le modèle, le remplit, le fait analyser autant
 * de fois qu'il veut, puis le soumet. Rien n'est créé avant la décision d'un
 * second utilisateur, qui lit les mêmes totaux et les mêmes lignes. À la
 * validation, tous les contrôles sont rejoués sur les lignes conservées : un
 * référentiel ou une ligne a pu changer entre-temps.
 * </p>
 *
 * <p>
 * Plusieurs imports peuvent se suivre (une direction après l'autre), un seul
 * attend à la fois par exercice. Un import ajoute des lignes, il n'en remplace
 * aucune : une combinaison déjà budgétée avec un autre crédit ou une autre
 * source est une erreur du fichier ; à l'identique, elle est passée.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ImportBudgetAdapter {

    private static final MakerCheckerEntityName TYPE = MakerCheckerEntityName.BUDGET_IMPORT;
    static final String TYPE_GED = "BUDGET_VERSION";
    /** Un budget de cinq mille lignes tient dans quelques centaines de kilo-octets. */
    static final long CLASSEUR_MAX = 5L * 1024 * 1024;
    private static final String TYPE_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final UtilsService utilsService;
    private final CircuitReferentielBudgetaire circuit;
    private final PerimetreBudgetaire perimetre;
    private final LecteurBudget lecteur;
    private final ModeleBudgetExcel modele;
    private final ControlesImportBudget controles;
    private final LigneBudgetaireAdapter lignes;
    private final LigneBudgetaireRepository ligneRepository;
    private final ExerciceBudgetaireRepository exerciceRepository;
    private final VersionBudgetRepository versionRepository;
    private final VersionBudgetLigneRepository versionLigneRepository;
    private final GedService ged;
    private final DocumentGedRepository documentRepository;
    private final Clock horloge;

    // ─── Modèle et analyse ──────────────────────────────────────────────────

    /** Le modèle vide, avec les référentiels actifs du jour en listes de choix. */
    @Transactional(readOnly = true)
    public FichierExport modele() {
        utilsService.hasPermission(Permissions.INIT_IMPORT_BUDGET_LIGNES);
        return new FichierExport("modele-budget-" + LocalDate.now(horloge) + ".xlsx", TYPE_XLSX, modele.produire());
    }

    /** Aperçu du fichier : totaux par section, ou erreurs ligne par ligne. N'écrit rien. */
    @Transactional(readOnly = true)
    public RapportBudgetOutput analyser(ImporterBudgetInput input) {
        utilsService.hasPermission(Permissions.INIT_IMPORT_BUDGET_LIGNES);
        ExerciceBudgetaireEntity exercice = lignes.exerciceOuvert(input.exerciceId());
        LecteurBudget.Contenu contenu = lecteur.lire(classeur(input.fichier()));
        return RapportBudgetOutput.depuis(contenu.lignes().size(), rapport(exercice, contenu));
    }

    // ─── Demande ────────────────────────────────────────────────────────────

    /**
     * Soumet le fichier. Les contrôles de l'aperçu sont rejoués : au premier
     * écart, 400 {@code BUDGET_EN_ERREUR} avec le rapport dans
     * {@code details}, et rien n'est écrit, ni en base ni dans la GED.
     */
    @Transactional
    public SubmissionOutput initImporter(ImporterBudgetInput input) {
        utilsService.hasPermission(Permissions.INIT_IMPORT_BUDGET_LIGNES);

        ExerciceBudgetaireEntity exercice = lignes.exerciceOuvert(input.exerciceId());
        LecteurBudget.Contenu contenu = lecteur.lire(classeur(input.fichier()));
        RapportBudget rapport = rapport(exercice, contenu);
        if (!rapport.valide()) {
            throw new RequeteInvalideException("BUDGET_EN_ERREUR",
                    "Le fichier comporte " + rapport.erreurs().size() + " erreur(s) : aucune ligne n'a été créée.",
                    Map.of("rapport", RapportBudgetOutput.depuis(contenu.lignes().size(), rapport)));
        }
        if (versionEnAttente(exercice.getId())) {
            throw dejaEnAttente(exercice);
        }

        UUID versionId = UUID.randomUUID();
        int numero = versionRepository.dernierNumero(exercice.getId()) + 1;
        DocumentGedEntity fichier = ged.archiverPieceMetier(input.fichier(), "xlsx", TYPE_GED, versionId,
                "BUDGET_IMPORT", "Budget " + exercice.getAnnee() + ", version importée n° " + numero,
                "budget;import;" + exercice.getAnnee(), 10);
        VersionBudgetEntity version = VersionBudgetEntity.builder()
                .id(versionId).exerciceId(exercice.getId()).numero(numero).etat(EtatVersionBudget.SOUMISE)
                .fichierId(fichier.getId()).fichierNom(fichier.getNomFichier())
                .commentaire(texte(input.commentaire()))
                .nbLignes(rapport.lignes().size())
                .totalFonctionnement(rapport.total(l -> l.sens() == SensBudgetaire.DEPENSE
                        && l.section() != SectionBudgetaire.INVESTISSEMENT))
                .totalInvestissement(rapport.total(l -> l.sens() == SensBudgetaire.DEPENSE
                        && l.section() == SectionBudgetaire.INVESTISSEMENT))
                .totalRecettes(rapport.total(l -> l.sens() == SensBudgetaire.RECETTE))
                .soumisPar(utilsService.getCurrentUserData().userId()).soumisLe(horloge.instant())
                .build();
        try {
            // Écriture immédiate : une soumission concurrente échoue ici, sur l'index « une seule version soumise ».
            version = versionRepository.saveAndFlush(version);
        } catch (DataIntegrityViolationException e) {
            throw dejaEnAttente(exercice);
        }
        versionLigneRepository.saveAll(rapport.lignes().stream().map(l -> conservee(versionId, l)).toList());
        UUID demandeId = circuit.soumettre(TYPE, versionId, new ImportBudgetEvent(versionId).versCharge(),
                OperationReferentiel.IMPORTER.typeMakerChecker());
        version.setDemandeId(demandeId);
        versionRepository.save(version);
        log.info("Budget {} : version {} soumise, {} ligne(s) (demande {}).", exercice.getAnnee(), numero,
                rapport.lignes().size(), demandeId);
        return new SubmissionOutput(demandeId, versionId);
    }

    /** Une demande expirée ne bloque pas l'exercice : sa version est rejetée au passage. */
    private boolean versionEnAttente(UUID exerciceId) {
        VersionBudgetEntity soumise = versionRepository.findByExerciceIdAndEtat(exerciceId, EtatVersionBudget.SOUMISE)
                .orElse(null);
        if (soumise == null) {
            return false;
        }
        if (circuit.demandeEnAttente(TYPE, soumise.getId())) {
            return true;
        }
        soumise.setEtat(EtatVersionBudget.REJETEE);
        soumise.setMotifRejet("Demande expirée sans décision.");
        versionRepository.saveAndFlush(soumise);
        return false;
    }

    private static ConflitMetierException dejaEnAttente(ExerciceBudgetaireEntity exercice) {
        return new ConflitMetierException("DEMANDE_EN_ATTENTE",
                "Un import du budget " + exercice.getAnnee() + " attend déjà sa validation.");
    }

    // ─── Décision ───────────────────────────────────────────────────────────

    /** Tranche un import ; validé, toutes ses lignes sont créées, ou aucune. */
    @Transactional
    public void decider(DeciderDemandeInput input) {
        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_BUDGET_IMPORT);

        CircuitReferentielBudgetaire.DecisionOuverte decision = circuit.ouvrirDecision(TYPE, input.requestId(),
                input.decision(), input.notes(), "Aucune demande d'import du budget ne porte cet identifiant.");
        VersionBudgetEntity version = trouver(ImportBudgetEvent.depuisCharge(decision.demande().getPayload()).versionId());
        if (version.getEtat() != EtatVersionBudget.SOUMISE) {
            throw new ConflitMetierException("DEMANDE_DEJA_TRANCHEE", "Cette version du budget a déjà été traitée.");
        }
        version.setValidePar(decision.validateur());
        version.setValideLe(horloge.instant());
        if (decision.acceptee()) {
            creerLignes(version, decision);
            version.setEtat(EtatVersionBudget.VALIDEE);
        } else {
            version.setEtat(EtatVersionBudget.REJETEE);
            version.setMotifRejet(input.notes().strip());
        }
        versionRepository.save(version);
        circuit.cloturer(decision, input.notes());
    }

    private void creerLignes(VersionBudgetEntity version, CircuitReferentielBudgetaire.DecisionOuverte decision) {
        ExerciceBudgetaireEntity exercice = lignes.exerciceOuvert(version.getExerciceId());
        List<LigneBudgetBrute> conservees = versionLigneRepository.findByVersionIdOrderByLigneFichier(version.getId())
                .stream().map(l -> new LigneBudgetBrute(l.getLigneFichier(), l.getStructureCode(), l.getElementCode(),
                        l.getNatureCode(), l.getSourceCode(), String.valueOf(l.getCredit()), l.getCommentaire()))
                .toList();
        RapportBudget rapport = controles.controler(exercice, conservees, Perimetre.GLOBAL);
        // Une ligne créée entre-temps, même identique, a été décidée ailleurs : le valideur n'approuve plus ce qu'il lit.
        int perimees = rapport.erreurs().isEmpty() ? rapport.dejaAuBudget() : Math.max(rapport.erreurs().size(),
                rapport.dejaAuBudget());
        if (perimees > 0) {
            throw new ConflitMetierException("IMPORT_PERIME",
                    "Les référentiels ou les lignes du budget ont changé depuis l'import : " + perimees
                            + " ligne(s) ne sont plus valables. Rejetez la demande ; le fichier sera réimporté.",
                    Map.of("rapport", RapportBudgetOutput.depuis(conservees.size(), rapport)));
        }
        Instant maintenant = horloge.instant();
        try {
            ligneRepository.saveAllAndFlush(rapport.lignes().stream().map(l -> LigneBudgetaireEntity.builder()
                    .id(LigneBudgetaireAdapter.identifiantPour(exercice.getId(), l.structureId(), l.elementId(), l.natureId()))
                    .exerciceId(exercice.getId()).structureId(l.structureId()).elementId(l.elementId())
                    .natureId(l.natureId()).sourceId(l.sourceId()).creditInitial(l.credit())
                    .versionImportId(version.getId()).demandeCreationId(decision.demande().getId())
                    .creePar(version.getSoumisPar()).creeLe(version.getSoumisLe())
                    .validePar(decision.validateur()).valideLe(maintenant).build()).toList());
        } catch (DataIntegrityViolationException e) {
            throw new ConflitMetierException("IMPORT_PERIME",
                    "Une ligne du fichier vient d'être créée par ailleurs : rechargez la demande avant de décider.");
        }
        log.info("Budget {} : version {} validée, {} ligne(s) créée(s).", exercice.getAnnee(), version.getNumero(),
                rapport.lignes().size());
    }

    // ─── Lectures ───────────────────────────────────────────────────────────

    /** Imports en attente que l'appelant peut trancher (les siens exclus). */
    @Transactional(readOnly = true)
    public PageRecord<DemandeBudgetaireOutput<VersionBudgetOutput>> demandesEnAttente(Pageable pageable) {
        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_BUDGET_IMPORT);
        return circuit.demandesEnAttente(TYPE, pageable, demande -> new ProjectionDemande<>(OperationReferentiel.IMPORTER,
                null, VersionBudgetOutput.depuis(trouver(ImportBudgetEvent.depuisCharge(demande.getPayload()).versionId()),
                NomsActeurs.AUCUN), null));
    }

    /** Versions importées d'un exercice, quel que soit leur sort, la plus récente d'abord. */
    @Transactional(readOnly = true)
    public PageRecord<VersionBudgetOutput> lister(ListerVersionsBudgetInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_LIGNE_INFO);
        exigerVueGlobale();
        if (input.exerciceId() == null) {
            throw new RequeteInvalideException("EXERCICE_OBLIGATOIRE", "Indiquez l'exercice dont vous voulez les versions.");
        }
        Page<VersionBudgetEntity> versions = versionRepository.findByExerciceId(input.exerciceId(),
                CircuitReferentielBudgetaire.page(input.pageable(), Sort.by("numero").descending()));
        NomsActeurs noms = circuit.noms(versions.stream().flatMap(v -> Stream.of(v.getSoumisPar(),
                v.getValidePar() == null ? "" : v.getValidePar())));
        return CircuitReferentielBudgetaire.versPageRecord(versions.map(v -> VersionBudgetOutput.depuis(v, noms)));
    }

    /** Lignes d'une version, dans l'ordre du fichier : ce que le validateur contrôle. */
    @Transactional(readOnly = true)
    public PageRecord<LigneVersionBudgetOutput> lignesDeVersion(LignesVersionBudgetInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_LIGNE_INFO);
        exigerVueGlobale();
        VersionBudgetEntity version = trouver(input.versionId());
        return CircuitReferentielBudgetaire.versPageRecord(versionLigneRepository.findByVersionId(version.getId(),
                        CircuitReferentielBudgetaire.page(input.pageable(), Sort.by("ligneFichier")))
                .map(LigneVersionBudgetOutput::depuis));
    }

    /** Le classeur tel qu'il a été importé. */
    @Transactional(readOnly = true)
    public FichierExport fichier(UUID versionId) {
        utilsService.hasPermission(Permissions.GET_BUDGET_LIGNE_INFO);
        exigerVueGlobale();
        VersionBudgetEntity version = trouver(versionId);
        DocumentGedEntity document = documentRepository.findById(version.getFichierId())
                .orElseThrow(() -> new RessourceIntrouvableException("Le classeur de cette version n'est plus archivé."));
        return new FichierExport(version.getFichierNom(), TYPE_XLSX, ged.lireContenu(document));
    }

    // ─── Outils ─────────────────────────────────────────────────────────────

    /** Une version porte toutes les structures : elle ne se lit pas depuis une unité. */
    private void exigerVueGlobale() {
        if (!perimetre.courant().toutes()) {
            throw new AccesRefuseException("Une version importée porte le budget de toutes les structures : "
                    + "elle se consulte avec la vue globale du budget.");
        }
    }

    private RapportBudget rapport(ExerciceBudgetaireEntity exercice, LecteurBudget.Contenu contenu) {
        return contenu.erreurs().isEmpty() ? controles.controler(exercice, contenu.lignes(), perimetre.courant())
                : new RapportBudget(List.of(), contenu.erreurs(), 0);
    }

    private static VersionBudgetLigneEntity conservee(UUID versionId, LigneBudget l) {
        return VersionBudgetLigneEntity.builder().id(UUID.randomUUID()).versionId(versionId).ligneFichier(l.ligne())
                .structureCode(l.structureCode()).elementCode(l.elementCode()).natureCode(l.natureCode())
                .sourceCode(l.sourceCode()).section(l.section()).sens(l.sens()).credit(l.credit())
                .commentaire(l.commentaire()).build();
    }

    private VersionBudgetEntity trouver(UUID id) {
        return versionRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Aucune version du budget ne porte cet identifiant."));
    }

    private static byte[] classeur(MultipartFile fichier) {
        if (fichier == null || fichier.isEmpty()) {
            throw new RequeteInvalideException("FICHIER_OBLIGATOIRE", "Joignez le classeur du budget.");
        }
        if (fichier.getSize() > CLASSEUR_MAX) {
            throw new RequeteInvalideException("FICHIER_TROP_VOLUMINEUX", "Le classeur dépasse 5 Mo.");
        }
        try {
            return fichier.getBytes();
        } catch (IOException e) {
            throw new RequeteInvalideException("FICHIER_ILLISIBLE", "Le classeur n'a pas pu être lu : renvoyez-le.");
        }
    }

    private static String texte(String saisi) {
        if (saisi == null || saisi.isBlank()) {
            return null;
        }
        if (saisi.strip().length() > 1000) {
            throw new RequeteInvalideException("COMMENTAIRE_TROP_LONG", "Le commentaire ne dépasse pas 1000 caractères.");
        }
        return saisi.strip();
    }
}
