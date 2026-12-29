package com.sodepa.erp.budgetaire.plan.infrastructure.adapter;

import com.sodepa.erp.budgetaire.campagne.application.EtapeCampagne;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.ChronogrammeCampagne;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.DeciderDemandeInput;
import com.sodepa.erp.budgetaire.commun.DemandeBudgetaireOutput;
import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.commun.OperationReferentiel;
import com.sodepa.erp.budgetaire.commun.ProjectionDemande;
import com.sodepa.erp.budgetaire.commun.UsageReferentiels;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.ExerciceBudgetaireAdapter;
import com.sodepa.erp.budgetaire.nomenclature.application.IndicateurCible;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.IndicateurElement;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.repo.ElementProgrammatiqueRepository;
import com.sodepa.erp.budgetaire.plan.application.comparaison.ComparateurPlans;
import com.sodepa.erp.budgetaire.plan.application.controle.ChampModifie;
import com.sodepa.erp.budgetaire.plan.application.controle.ContexteControlePlan;
import com.sodepa.erp.budgetaire.plan.application.controle.ContexteControlePlan.ResponsablePlan;
import com.sodepa.erp.budgetaire.plan.application.controle.ControlesPlan;
import com.sodepa.erp.budgetaire.plan.application.controle.EcartPlan;
import com.sodepa.erp.budgetaire.plan.application.controle.ElementPlan;
import com.sodepa.erp.budgetaire.plan.application.controle.RapportPlan;
import com.sodepa.erp.budgetaire.plan.application.controle.TypeEcart;
import com.sodepa.erp.budgetaire.plan.application.inputs.AnalyserPlanInput;
import com.sodepa.erp.budgetaire.plan.application.inputs.DocumentPlanInput;
import com.sodepa.erp.budgetaire.plan.application.inputs.EcartsPlanInput;
import com.sodepa.erp.budgetaire.plan.application.inputs.ImporterPlanInput;
import com.sodepa.erp.budgetaire.plan.application.lecture.LecteurPlan;
import com.sodepa.erp.budgetaire.plan.application.outputs.RapportPlanOutput;
import com.sodepa.erp.budgetaire.plan.application.outputs.StatutPlanVersion;
import com.sodepa.erp.budgetaire.plan.application.outputs.VersionPlanOutput;
import com.sodepa.erp.budgetaire.plan.infrastructure.entities.AvertissementPlanVersion;
import com.sodepa.erp.budgetaire.plan.infrastructure.entities.ChampEcart;
import com.sodepa.erp.budgetaire.plan.infrastructure.entities.EtatPlanVersion;
import com.sodepa.erp.budgetaire.plan.infrastructure.entities.PlanVersionEcartEntity;
import com.sodepa.erp.budgetaire.plan.infrastructure.entities.PlanVersionElementEntity;
import com.sodepa.erp.budgetaire.plan.infrastructure.entities.PlanVersionEntity;
import com.sodepa.erp.budgetaire.plan.infrastructure.event.ImportPlanEvent;
import com.sodepa.erp.budgetaire.plan.infrastructure.lecture.ModelePlanExcel;
import com.sodepa.erp.budgetaire.plan.infrastructure.repo.PlanVersionEcartRepository;
import com.sodepa.erp.budgetaire.plan.infrastructure.repo.PlanVersionElementRepository;
import com.sodepa.erp.budgetaire.plan.infrastructure.repo.PlanVersionRepository;
import com.sodepa.erp.ged.application.GedService;
import com.sodepa.erp.ged.infrastructure.entities.DocumentGedEntity;
import com.sodepa.erp.ged.infrastructure.repo.DocumentGedRepository;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.SortedSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Import et versions du plan de codification (US-BUD-106, F-BUD-002).
 *
 * <p>
 * Le parcours : le chef du budget télécharge le plan en vigueur au format du
 * modèle, le corrige, le fait analyser à blanc autant de fois qu'il veut, puis
 * le soumet avec l'acte signé du DG. Un second utilisateur valide : les
 * créations, modifications et réactivations s'appliquent aussitôt, les retraits
 * à la date d'effet ({@link RetraitsPlanCodification}).
 * </p>
 *
 * <p>
 * La lecture du fichier ({@link LecteurPlan}), ses contrôles
 * ({@link ControlesPlan}) et le calcul des écarts ({@link ComparateurPlans})
 * sont séparés : si la SODEPA impose son propre fichier, seul le lecteur
 * change. Cet adaptateur porte ce qui touche à la base, à la GED et au
 * maker-checker, et les droits.
 * </p>
 *
 * <p>
 * Un seul circuit à la fois sur l'arbre : pas d'import tant qu'une demande
 * attend sur un élément de la nomenclature, et l'inverse (conception, D9). À la
 * validation, les écarts sont recalculés : si l'arbre a bougé, le validateur
 * n'approuve pas autre chose que ce qu'il a lu.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PlanCodificationAdapter {

    static final String TYPE_GED = "BUDGET_PLAN_CODIFICATION";
    static final String CATEGORIE_PLAN_SIGNE = "PLAN_CODIFICATION_SIGNE";
    static final String CATEGORIE_CLASSEUR = "PLAN_CODIFICATION_IMPORT";
    /** Comme la résolution du CA : choix provisoire, en attendant la politique d'archivage de la SODEPA. */
    static final int CONSERVATION_ANNEES = 10;

    /** Un plan de quelques centaines d'éléments tient en quelques dizaines de kilo-octets. */
    static final long CLASSEUR_MAX = 2L * 1024 * 1024;
    /** Un scan de quelques pages, comme les actes de l'exercice. */
    static final long PDF_MAX = 10L * 1024 * 1024;
    static final int REFERENCE_MAX = 50;

    static final String TYPE_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final byte[] SIGNATURE_PDF = "%PDF-".getBytes(StandardCharsets.US_ASCII);
    private static final DateTimeFormatter DATE_FR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final UtilsService utilsService;
    private final CircuitReferentielBudgetaire circuit;
    private final LecteurPlan lecteur;
    private final ModelePlanExcel modelePlan;
    private final ElementProgrammatiqueRepository elementRepository;
    private final UserRepository utilisateurRepository;
    private final UsageReferentiels usageReferentiels;
    private final PlanVersionRepository versionRepository;
    private final PlanVersionElementRepository instantaneRepository;
    private final PlanVersionEcartRepository ecartRepository;
    private final GedService ged;
    private final DocumentGedRepository documentRepository;
    private final RetraitsPlanCodification retraits;
    private final ChronogrammeCampagne chronogramme;
    private final Clock horloge;

    // ─── Modèle et analyse ──────────────────────────────────────────────────

    /** Le modèle d'import, prérempli avec les éléments actifs du plan en vigueur, dans l'ordre de l'arbre. */
    @Transactional(readOnly = true)
    public FichierExport modele() {
        utilsService.hasPermission(Permissions.INIT_IMPORT_BUDGET_PLAN_CODIFICATION);

        List<ElementPlan> actifs = enOrdreArbre(arbreEnVigueur().stream().filter(ElementPlan::actif).toList());
        return new FichierExport("plan-codification-" + LocalDate.now(horloge) + ".xlsx", TYPE_XLSX,
                modelePlan.produire(actifs));
    }

    /**
     * Analyse à blanc : le rapport, sans rien écrire. Rend 200 même pour un
     * fichier en erreur : c'est le rapport que l'écran affiche.
     *
     * <p>Sans date d'effet, celle du 1er janvier suivant : le cas d'un plan
     * préparé pour l'exercice à venir.</p>
     */
    @Transactional(readOnly = true)
    public RapportPlanOutput analyser(AnalyserPlanInput input) {
        utilsService.hasPermission(Permissions.INIT_IMPORT_BUDGET_PLAN_CODIFICATION);

        LocalDate dateEffet = input.dateEffet() != null ? input.dateEffet()
                : LocalDate.of(LocalDate.now(horloge).getYear() + 1, 1, 1);
        RapportPlan rapport = analyse(classeur(input.fichier()), dateEffet);
        return RapportPlanOutput.depuis(rapport, nommerResponsables(rapport.ecarts()));
    }

    // ─── Soumission ─────────────────────────────────────────────────────────

    /**
     * Soumet une version signée du plan.
     *
     * <p>
     * Les contrôles de l'analyse sont rejoués : un fichier modifié entre
     * l'analyse et la soumission n'échappe à rien. S'il reste une erreur, la
     * réponse est 400 {@code PLAN_EN_ERREUR} avec le rapport dans
     * {@code details}, et rien n'est écrit, ni en base ni dans la GED. Sinon,
     * le PDF signé et le classeur sont archivés dans la GED, liés à la version,
     * et la version attend la décision d'un second utilisateur.
     * </p>
     */
    @Transactional
    public SubmissionOutput initImporter(ImporterPlanInput input) {
        utilsService.hasPermission(Permissions.INIT_IMPORT_BUDGET_PLAN_CODIFICATION);

        LocalDate aujourdhui = LocalDate.now(horloge);
        String reference = controlerSignature(input, aujourdhui);
        byte[] contenu = classeur(input.fichier());
        controlerDateEffet(input.dateEffet(), aujourdhui);
        rejeterVersionsExpirees();
        if (!versionRepository.findByEtat(EtatPlanVersion.SOUMISE).isEmpty()) {
            throw versionEnAttente();
        }
        refuserSiNomenclatureEnAttente();

        RapportPlan rapport = analyse(contenu, input.dateEffet());
        if (!rapport.valide()) {
            throw new RequeteInvalideException("PLAN_EN_ERREUR",
                    "Le fichier comporte " + rapport.erreurs().size() + " erreur(s) : rien n'a été chargé.",
                    Map.of("rapport", RapportPlanOutput.depuis(rapport, nommerResponsables(rapport.ecarts()))));
        }

        UUID versionId = UUID.randomUUID();
        String objet = "plan de codification n° " + reference + " du " + DATE_FR.format(input.dateSignature())
                + ", en vigueur le " + DATE_FR.format(input.dateEffet());
        DocumentGedEntity pdf = ged.archiverPieceMetier(input.document(), "pdf", TYPE_GED, versionId,
                CATEGORIE_PLAN_SIGNE, "Version signée du " + objet,
                "plan de codification;budget;" + reference, CONSERVATION_ANNEES);
        DocumentGedEntity xlsx = ged.archiverPieceMetier(input.fichier(), "xlsx", TYPE_GED, versionId,
                CATEGORIE_CLASSEUR, "Classeur importé du " + objet,
                "plan de codification;budget;import;" + reference, CONSERVATION_ANNEES);

        PlanVersionEntity version = PlanVersionEntity.builder()
                .id(versionId)
                .referenceSignature(reference)
                .dateSignature(input.dateSignature())
                .dateEffet(input.dateEffet())
                .etat(EtatPlanVersion.SOUMISE)
                .documentSigneId(pdf.getId())
                .documentSigneFichier(pdf.getNomFichier())
                .fichierImportId(xlsx.getId())
                .fichierImportNom(xlsx.getNomFichier())
                .nbCrees(rapport.compte(TypeEcart.CREATION))
                .nbModifies(rapport.compte(TypeEcart.MODIFICATION))
                .nbReactives(rapport.compte(TypeEcart.REACTIVATION))
                .nbRetires(rapport.compte(TypeEcart.RETRAIT))
                .nbInchanges(rapport.inchanges())
                .avertissements(rapport.avertissements().stream()
                        .map(a -> new AvertissementPlanVersion(a.onglet(), a.ligne(), a.code(), a.message()))
                        .collect(Collectors.toCollection(ArrayList::new)))
                .soumisPar(utilsService.getCurrentUserData().userId())
                .soumisLe(horloge.instant())
                .build();
        try {
            // Écriture immédiate : une soumission concurrente échoue ici, sur l'index
            // « une seule version soumise », et non au commit en 500.
            versionRepository.saveAndFlush(version);
        } catch (DataIntegrityViolationException e) {
            throw versionEnAttente();
        }
        instantaneRepository.saveAll(instantane(versionId, rapport.plan()));
        ecartRepository.saveAll(ecartsAConserver(versionId, rapport.ecarts()));

        UUID demandeId = circuit.soumettre(MakerCheckerEntityName.BUDGET_PLAN_CODIFICATION, versionId,
                new ImportPlanEvent(versionId).versCharge(), OperationReferentiel.IMPORTER.typeMakerChecker());
        version.setDemandeId(demandeId);
        versionRepository.save(version);
        chronogramme.faite(exerciceOuvertPar(version), EtapeCampagne.PROJET_CODIFICATION);
        log.info("Plan de codification {} au {} soumis : {} créé(s), {} modifié(s), {} réactivé(s), {} retiré(s) "
                        + "(version {}, demande {}).", reference, input.dateEffet(), version.getNbCrees(),
                version.getNbModifies(), version.getNbReactives(), version.getNbRetires(), versionId, demandeId);
        return new SubmissionOutput(demandeId, versionId);
    }

    // ─── Décision ───────────────────────────────────────────────────────────

    /**
     * Tranche l'import d'un plan.
     *
     * <p>
     * Une validation recalcule les écarts entre l'instantané et l'arbre du
     * moment. S'ils diffèrent de ceux que le validateur a lus, ou si une règle
     * n'est plus respectée (responsable désactivé, élément à retirer budgété
     * entre-temps), la validation est refusée et la demande reste en attente :
     * le validateur la rejette, et l'auteur réimporte.
     * </p>
     */
    @Transactional
    public void decider(DeciderDemandeInput input) {
        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_BUDGET_PLAN_CODIFICATION);

        CircuitReferentielBudgetaire.DecisionOuverte decision = circuit.ouvrirDecision(
                MakerCheckerEntityName.BUDGET_PLAN_CODIFICATION, input.requestId(), input.decision(), input.notes(),
                "Aucune demande d'import de plan de codification ne porte cet identifiant.");
        PlanVersionEntity version = trouver(ImportPlanEvent.depuisCharge(decision.demande().getPayload()).versionId());
        if (version.getEtat() != EtatPlanVersion.SOUMISE) {
            throw new ConflitMetierException("DEMANDE_DEJA_TRANCHEE", "Cette version du plan a déjà été traitée.");
        }

        if (decision.acceptee()) {
            appliquer(version, decision.demande(), decision.validateur());
        } else {
            version.setEtat(EtatPlanVersion.REJETEE);
            version.setMotifRejet(input.notes().strip());
            version.setValidePar(decision.validateur());
            version.setValideLe(horloge.instant());
            versionRepository.save(version);
            chronogramme.aRefaire(exerciceOuvertPar(version), EtapeCampagne.PROJET_CODIFICATION);
            log.info("Plan de codification {} rejeté (version {}).", version.getReferenceSignature(), version.getId());
        }
        circuit.cloturer(decision, input.notes());
    }

    private void appliquer(PlanVersionEntity version, MakerCheckerRequestEntity demande, String validateur) {
        LocalDate aujourdhui = LocalDate.now(horloge);
        List<ElementPlan> plan = instantaneRepository.findByVersionIdOrderByLigneFichierAsc(version.getId()).stream()
                .map(PlanCodificationAdapter::versElementPlan)
                .toList();
        controlerResponsablesToujoursActifs(plan);

        List<ElementProgrammatiqueEntity> entites = elementRepository.findAll(Sort.by("code"));
        ComparateurPlans.Resultat ecarts = ComparateurPlans.comparer(versElementsPlan(entites), plan);
        List<EcartPlan> lus = ecartRepository.findByVersionIdOrderByRangAsc(version.getId()).stream()
                .map(PlanCodificationAdapter::versEcart)
                .toList();
        if (!ecarts.ecarts().equals(lus)) {
            throw new ConflitMetierException("PLAN_MODIFIE_ENTRE_TEMPS",
                    "La nomenclature a changé depuis l'import : les écarts ne sont plus ceux du rapport. "
                            + "Rejetez la demande ; le plan sera réimporté sur la nomenclature actuelle.");
        }
        Map<String, ElementProgrammatiqueEntity> parCode = entites.stream()
                .collect(Collectors.toMap(ElementProgrammatiqueEntity::getCode, Function.identity(),
                        (a, b) -> a, LinkedHashMap::new));
        controlerRetraitsToujoursLibres(ecarts.ecarts(), parCode, version.getDateEffet().getYear());
        remplacerVersionProgrammeeDeMemeDate(version, aujourdhui);

        Map<String, ElementPlan> planParCode = plan.stream()
                .collect(Collectors.toMap(ElementPlan::code, Function.identity()));
        Instant maintenant = horloge.instant();
        // Parents avant enfants : un élément créé se rattache à un parent créé juste avant.
        List<EcartPlan> ordre = ecarts.ecarts().stream()
                .sorted(Comparator.comparing(EcartPlan::niveau))
                .toList();
        try {
            for (EcartPlan ecart : ordre) {
                ElementPlan voulu = planParCode.get(ecart.code());
                switch (ecart.type()) {
                    case CREATION -> {
                        ElementProgrammatiqueEntity cree = creer(voulu, parCode, demande, validateur, maintenant);
                        parCode.put(cree.getCode(), elementRepository.save(cree));
                    }
                    case MODIFICATION, REACTIVATION -> {
                        ElementProgrammatiqueEntity element = parCode.get(ecart.code());
                        element.setLibelle(voulu.libelle());
                        element.setDescription(voulu.description());
                        element.setResponsableId(voulu.responsableId());
                        element.setIndicateurs(versStockage(voulu.indicateurs()));
                        element.setActif(true);
                        element.setMotifDesactivation(null);
                        element.setModifiePar(demande.getMakerId());
                        element.setModifieLe(maintenant);
                    }
                    case RETRAIT -> {
                        ElementProgrammatiqueEntity element = parCode.get(ecart.code());
                        element.setRetraitPrevuLe(version.getDateEffet());
                        element.setRetraitVersionId(version.getId());
                    }
                }
            }
            // Un élément du plan n'attend plus le retrait qu'une version remplacée lui avait programmé (D10).
            for (ElementPlan voulu : plan) {
                ElementProgrammatiqueEntity element = parCode.get(voulu.code());
                element.setRetraitPrevuLe(null);
                element.setRetraitVersionId(null);
            }
            elementRepository.flush();

            version.setEtat(EtatPlanVersion.VALIDEE);
            version.setValidePar(validateur);
            version.setValideLe(maintenant);
            versionRepository.saveAndFlush(version);
        } catch (ObjectOptimisticLockingFailureException | DataIntegrityViolationException e) {
            throw new ConflitMetierException("PLAN_MODIFIE_ENTRE_TEMPS",
                    "La nomenclature vient d'être modifiée : rechargez la demande avant de décider.");
        }
        if (!version.getDateEffet().isAfter(aujourdhui)) {
            retraits.appliquerEchus();
        }
        chronogramme.faite(exerciceOuvertPar(version), EtapeCampagne.SIGNATURE_CODIFICATION);
        log.info("Plan de codification {} validé : {} créé(s), {} modifié(s), {} réactivé(s), {} retrait(s) au {} "
                        + "(version {}, demande {}).", version.getReferenceSignature(), version.getNbCrees(),
                version.getNbModifies(), version.getNbReactives(), version.getNbRetires(), version.getDateEffet(),
                version.getId(), demande.getId());
    }

    private ElementProgrammatiqueEntity creer(ElementPlan voulu, Map<String, ElementProgrammatiqueEntity> parCode,
                                              MakerCheckerRequestEntity demande, String validateur, Instant maintenant) {
        UUID parentId = voulu.codeParent() == null ? null : parCode.get(voulu.codeParent()).getId();
        return ElementProgrammatiqueEntity.builder()
                .id(UUID.randomUUID())
                .code(voulu.code())
                .libelle(voulu.libelle())
                .description(voulu.description())
                .niveau(voulu.niveau())
                .parentId(parentId)
                .responsableId(voulu.responsableId())
                .indicateurs(versStockage(voulu.indicateurs()))
                .actif(true)
                .demandeCreationId(demande.getId())
                .creePar(demande.getMakerId())
                .creeLe(demande.getCreatedAt())
                .validePar(validateur)
                .valideLe(maintenant)
                .build();
    }

    /**
     * Une version validée, pas encore en vigueur, à la même date d'effet est
     * remplacée : c'est l'erratum d'un plan signé (conception, D10). Ses
     * retraits sont recalculés par la nouvelle version.
     */
    private void remplacerVersionProgrammeeDeMemeDate(PlanVersionEntity version, LocalDate aujourdhui) {
        List<PlanVersionEntity> memeDate = versionRepository.findByEtat(EtatPlanVersion.VALIDEE).stream()
                .filter(v -> v.getDateEffet().equals(version.getDateEffet()))
                .toList();
        for (PlanVersionEntity ancienne : memeDate) {
            if (!ancienne.getDateEffet().isAfter(aujourdhui)) {
                throw new ConflitMetierException("PLAN_DATE_EFFET_ANTERIEURE",
                        "La version n° " + ancienne.getNumero() + " est en vigueur depuis le "
                                + DATE_FR.format(ancienne.getDateEffet()) + " : rejetez la demande.");
            }
            ancienne.setEtat(EtatPlanVersion.REMPLACEE);
        }
        if (!memeDate.isEmpty()) {
            versionRepository.saveAllAndFlush(memeDate);
        }
    }

    private void controlerResponsablesToujoursActifs(List<ElementPlan> plan) {
        Set<UUID> ids = plan.stream().map(ElementPlan::responsableId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<UUID> actifs = utilisateurRepository.findAllById(ids).stream()
                .filter(UtilisateurEntity::isActif)
                .map(UtilisateurEntity::getId)
                .collect(Collectors.toSet());
        List<String> desactives = plan.stream()
                .filter(e -> e.responsableId() != null && !actifs.contains(e.responsableId()))
                .map(e -> e.code() + " (" + e.responsableLogin() + ")")
                .toList();
        if (!desactives.isEmpty()) {
            throw new ConflitMetierException("RESPONSABLE_INACTIF",
                    "Des responsables désignés par le plan ne sont plus des utilisateurs actifs : "
                            + String.join(", ", desactives) + ". Rejetez la demande et réimportez le plan.",
                    Map.of("elements", desactives));
        }
    }

    private void controlerRetraitsToujoursLibres(List<EcartPlan> ecarts, Map<String, ElementProgrammatiqueEntity> parCode,
                                                 int anneeEffet) {
        List<UUID> retires = ecarts.stream()
                .filter(e -> e.type() == TypeEcart.RETRAIT)
                .map(e -> parCode.get(e.code()).getId())
                .toList();
        if (retires.isEmpty()) {
            return;
        }
        Map<UUID, SortedSet<Integer>> cites = usageReferentiels.exercicesCitant(retires, anneeEffet);
        if (!cites.isEmpty()) {
            List<String> codes = parCode.values().stream()
                    .filter(e -> cites.containsKey(e.getId()))
                    .map(ElementProgrammatiqueEntity::getCode)
                    .sorted()
                    .toList();
            throw new ConflitMetierException("ELEMENT_RETIRE_UTILISE",
                    "Des éléments que le plan retire portent maintenant des lignes de l'exercice " + anneeEffet
                            + " ou suivants : " + String.join(", ", codes) + ". Rejetez la demande.",
                    Map.of("elements", codes));
        }
    }

    // ─── Lectures ───────────────────────────────────────────────────────────

    /** Demandes d'import que l'appelant peut trancher, avec la version proposée (les siennes exclues). */
    @Transactional(readOnly = true)
    public PageRecord<DemandeBudgetaireOutput<VersionPlanOutput>> demandesEnAttente(Pageable pageable) {
        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_BUDGET_PLAN_CODIFICATION);

        LocalDate aujourdhui = LocalDate.now(horloge);
        UUID enVigueur = versionEnVigueur(aujourdhui);
        return circuit.demandesEnAttente(MakerCheckerEntityName.BUDGET_PLAN_CODIFICATION, pageable, demande -> {
            PlanVersionEntity version = trouver(ImportPlanEvent.depuisCharge(demande.getPayload()).versionId());
            return new ProjectionDemande<>(OperationReferentiel.IMPORTER, null,
                    VersionPlanOutput.depuis(version, statut(version, enVigueur, aujourdhui),
                            NomsActeurs.AUCUN), null);
        });
    }

    /** Écarts conservés d'une version, par type puis par code : le rapport que lit le validateur. */
    @Transactional(readOnly = true)
    public PageRecord<EcartPlan> ecarts(EcartsPlanInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_NOMENCLATURE_INFO);

        PlanVersionEntity version = trouver(input.versionId());
        Pageable page = CircuitReferentielBudgetaire.page(input.pageable(), Sort.by("rang"));
        Page<PlanVersionEcartEntity> ecarts = input.type() == null
                ? ecartRepository.findByVersionId(version.getId(), page)
                : ecartRepository.findByVersionIdAndType(version.getId(), input.type(), page);
        List<EcartPlan> nommes = nommerResponsables(ecarts.map(PlanCodificationAdapter::versEcart).getContent());
        return CircuitReferentielBudgetaire.versPageRecord(
                new PageImpl<>(nommes, ecarts.getPageable(), ecarts.getTotalElements()));
    }

    /**
     * Les mêmes écarts, le responsable écrit « Awa Diallo (a.diallo) ».
     *
     * <p>
     * Un écart se calcule et se conserve avec l'identifiant de connexion, comme
     * dans le classeur : la validation recalcule les écarts et les compare à
     * ceux qui ont été lus, donc le nom ne s'ajoute qu'à l'affichage.
     * L'identifiant reste à côté, pour retrouver la cellule du classeur et
     * distinguer deux homonymes ; un compte supprimé garde le sien, seul.
     * </p>
     */
    List<EcartPlan> nommerResponsables(List<EcartPlan> ecarts) {
        Set<String> logins = ecarts.stream().flatMap(e -> e.champs().stream())
                .filter(c -> ComparateurPlans.RESPONSABLE.equals(c.champ()))
                .flatMap(c -> Stream.of(c.avant(), c.apres()).filter(Objects::nonNull))
                .collect(Collectors.toSet());
        if (logins.isEmpty()) {
            return ecarts;
        }
        Map<String, String> noms = new HashMap<>();
        for (UtilisateurEntity u : utilisateurRepository.findByUsernameIn(logins)) {
            String nom = CircuitReferentielBudgetaire.nomComplet(u);
            if (nom != null) {
                noms.put(u.getUsername(), nom + " (" + u.getUsername() + ")");
            }
        }
        return ecarts.stream()
                .map(e -> new EcartPlan(e.type(), e.code(), e.niveau(), e.libelle(), e.champs().stream()
                        .map(c -> ComparateurPlans.RESPONSABLE.equals(c.champ())
                                ? new ChampModifie(c.champ(), nomme(c.avant(), noms), nomme(c.apres(), noms)) : c)
                        .toList()))
                .toList();
    }

    private static String nomme(String login, Map<String, String> noms) {
        return login == null ? null : noms.getOrDefault(login, login);
    }

    /**
     * Une pièce de la version : le plan signé ou le classeur importé. Seules les
     * pièces liées à cette version se lisent ici.
     */
    @Transactional(readOnly = true)
    public FichierExport document(DocumentPlanInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_NOMENCLATURE_INFO);

        PlanVersionEntity version = trouver(input.versionId());
        DocumentGedEntity document = documentRepository.findById(input.documentId())
                .filter(d -> TYPE_GED.equals(d.getTypeEntite()) && version.getId().equals(d.getEntiteId()))
                .orElseThrow(() -> new RessourceIntrouvableException(
                        "Ce document n'est pas une pièce de cette version du plan de codification."));
        byte[] contenu = ged.lireContenu(document);
        return new FichierExport(document.getNomFichier(), estUnPdf(contenu) ? "application/pdf" : TYPE_XLSX, contenu);
    }

    // ─── Analyse ────────────────────────────────────────────────────────────

    private RapportPlan analyse(byte[] contenu, LocalDate dateEffet) {
        List<ElementProgrammatiqueEntity> entites = elementRepository.findAll(Sort.by("code"));
        Map<String, UUID> idsParCode = new HashMap<>();
        entites.forEach(e -> idsParCode.put(e.getCode(), e.getId()));
        return ControlesPlan.controler(lecteur.lire(contenu), versElementsPlan(entites),
                new Contexte(dateEffet.getYear(), idsParCode));
    }

    /** Ce que les contrôles demandent à la base, résolu par code. */
    private final class Contexte implements ContexteControlePlan {

        private final int anneeEffet;
        private final Map<String, UUID> idsParCode;
        private final Map<String, Optional<ResponsablePlan>> responsables = new HashMap<>();

        private Contexte(int anneeEffet, Map<String, UUID> idsParCode) {
            this.anneeEffet = anneeEffet;
            this.idsParCode = idsParCode;
        }

        @Override
        public int anneeEffet() {
            return anneeEffet;
        }

        @Override
        public Optional<ResponsablePlan> responsableActif(String login) {
            return responsables.computeIfAbsent(login, l -> utilisateurRepository.findByUsername(l)
                    .or(() -> utilisateurRepository.findByUsername(l.toLowerCase(Locale.ROOT)))
                    .filter(UtilisateurEntity::isActif)
                    .map(u -> new ResponsablePlan(u.getId(), u.getUsername())));
        }

        @Override
        public Map<String, SortedSet<Integer>> exercicesGouvernesCitant(Collection<String> codes) {
            Map<UUID, SortedSet<Integer>> parId = usageReferentiels.exercicesCitant(ids(codes), anneeEffet);
            Map<String, SortedSet<Integer>> parCode = new HashMap<>();
            codes.forEach(code -> {
                SortedSet<Integer> annees = parId.get(idsParCode.get(code));
                if (annees != null) {
                    parCode.put(code, annees);
                }
            });
            return parCode;
        }

        @Override
        public Set<String> budgetesSurExerciceOuvert(Collection<String> codes) {
            Set<UUID> budgetes = usageReferentiels.elementsBudgetesSurExerciceOuvert(ids(codes));
            return codes.stream().filter(c -> budgetes.contains(idsParCode.get(c))).collect(Collectors.toSet());
        }

        private List<UUID> ids(Collection<String> codes) {
            return codes.stream().map(idsParCode::get).filter(Objects::nonNull).toList();
        }
    }

    /** L'arbre en vigueur, éléments désactivés compris, sous la forme commune des plans. */
    List<ElementPlan> arbreEnVigueur() {
        return versElementsPlan(elementRepository.findAll(Sort.by("code")));
    }

    private List<ElementPlan> versElementsPlan(List<ElementProgrammatiqueEntity> elements) {
        Map<UUID, String> codes = elements.stream()
                .collect(Collectors.toMap(ElementProgrammatiqueEntity::getId, ElementProgrammatiqueEntity::getCode));
        List<UUID> responsables = elements.stream().map(ElementProgrammatiqueEntity::getResponsableId)
                .filter(Objects::nonNull).distinct().toList();
        Map<UUID, String> logins = responsables.isEmpty() ? Map.of()
                : utilisateurRepository.findAllById(responsables).stream()
                .collect(Collectors.toMap(UtilisateurEntity::getId, UtilisateurEntity::getUsername));
        return elements.stream()
                .map(e -> new ElementPlan(e.getCode(), e.getNiveau(),
                        e.getParentId() == null ? null : codes.get(e.getParentId()),
                        e.getLibelle(), e.getDescription(), e.getResponsableId(),
                        e.getResponsableId() == null ? null : logins.get(e.getResponsableId()),
                        e.getIndicateurs().stream()
                                .map(i -> new IndicateurCible(i.getLibelle(), i.getUnite(), i.getCible()))
                                .toList(),
                        e.isActif(), null))
                .toList();
    }

    /** Programmes par code, chacun suivi de sa branche, en profondeur : l'ordre de lecture d'un plan. */
    static List<ElementPlan> enOrdreArbre(List<ElementPlan> elements) {
        Map<String, List<ElementPlan>> enfants = new HashMap<>();
        List<ElementPlan> racines = new ArrayList<>();
        Set<String> codes = elements.stream().map(ElementPlan::code).collect(Collectors.toSet());
        for (ElementPlan e : elements) {
            if (e.codeParent() == null || !codes.contains(e.codeParent())) {
                racines.add(e);
            } else {
                enfants.computeIfAbsent(e.codeParent(), k -> new ArrayList<>()).add(e);
            }
        }
        List<ElementPlan> ordre = new ArrayList<>();
        racines.stream().sorted(Comparator.comparing(ElementPlan::code)).forEach(r -> parcourir(r, enfants, ordre));
        return ordre;
    }

    private static void parcourir(ElementPlan e, Map<String, List<ElementPlan>> enfants, List<ElementPlan> ordre) {
        ordre.add(e);
        enfants.getOrDefault(e.code(), List.of()).stream()
                .sorted(Comparator.comparing(ElementPlan::code))
                .forEach(enfant -> parcourir(enfant, enfants, ordre));
    }

    // ─── Règles de la soumission ────────────────────────────────────────────

    /** Classeur déposé, en octets ; obligatoire et de taille raisonnable. */
    private static byte[] classeur(MultipartFile fichier) {
        if (fichier == null || fichier.isEmpty()) {
            throw new RequeteInvalideException("FICHIER_OBLIGATOIRE",
                    "Joignez le classeur du plan de codification (.xlsx).");
        }
        if (fichier.getSize() > CLASSEUR_MAX) {
            throw new RequeteInvalideException("FICHIER_TROP_VOLUMINEUX",
                    "Le classeur dépasse " + CLASSEUR_MAX / (1024 * 1024) + " Mo : ce n'est pas un plan de codification.");
        }
        try {
            return fichier.getBytes();
        } catch (IOException e) {
            throw new RequeteInvalideException("FICHIER_ILLISIBLE", "Le classeur n'a pas pu être lu.");
        }
    }

    /**
     * Référence, dates et PDF signé : les manquants sont tous signalés d'un
     * coup, sous {@code details.champsManquants}, comme pour les actes de
     * l'exercice. Rend la référence, sans espaces autour.
     */
    private static String controlerSignature(ImporterPlanInput input, LocalDate aujourdhui) {
        String reference = input.reference() == null ? "" : input.reference().strip();
        List<String> manquants = new ArrayList<>();
        if (reference.isEmpty()) {
            manquants.add("reference");
        }
        if (input.dateSignature() == null) {
            manquants.add("dateSignature");
        }
        if (input.dateEffet() == null) {
            manquants.add("dateEffet");
        }
        if (input.document() == null || input.document().isEmpty()) {
            manquants.add("document");
        }
        if (!manquants.isEmpty()) {
            throw new RequeteInvalideException("PLAN_SIGNATURE_INCOMPLETE",
                    "Indiquez la référence de signature, les dates de signature et d'effet, et joignez le plan signé.",
                    Map.of("champsManquants", manquants));
        }
        if (reference.length() > REFERENCE_MAX) {
            throw new RequeteInvalideException("PLAN_REFERENCE_TROP_LONGUE",
                    "La référence de signature ne dépasse pas " + REFERENCE_MAX + " caractères.");
        }
        if (input.dateSignature().isAfter(aujourdhui)) {
            throw new RequeteInvalideException("PLAN_DATE_SIGNATURE_FUTURE",
                    "La date de signature ne peut pas être postérieure à aujourd'hui.");
        }
        if (input.document().getSize() > PDF_MAX) {
            throw new RequeteInvalideException("PLAN_PDF_TROP_VOLUMINEUX",
                    "Le plan signé dépasse " + PDF_MAX / (1024 * 1024) + " Mo.");
        }
        try (InputStream flux = input.document().getInputStream()) {
            if (!Arrays.equals(flux.readNBytes(SIGNATURE_PDF.length), SIGNATURE_PDF)) {
                throw new RequeteInvalideException("PLAN_PAS_PDF", "Joignez le plan signé au format PDF.");
            }
        } catch (IOException e) {
            throw new RequeteInvalideException("PLAN_PAS_PDF", "Joignez le plan signé au format PDF.");
        }
        return reference;
    }

    /**
     * Les versions se succèdent : une nouvelle version prend effet après la
     * dernière validée, ou à la même date si celle-ci n'est pas encore en
     * vigueur, pour la remplacer (conception, D10).
     */
    private void controlerDateEffet(LocalDate dateEffet, LocalDate aujourdhui) {
        Optional<PlanVersionEntity> derniere = versionRepository.findFirstByEtatOrderByDateEffetDesc(EtatPlanVersion.VALIDEE);
        if (derniere.isEmpty()) {
            return;
        }
        LocalDate date = derniere.get().getDateEffet();
        boolean anterieure = dateEffet.isBefore(date) || (dateEffet.equals(date) && !date.isAfter(aujourdhui));
        if (anterieure) {
            throw new ConflitMetierException("PLAN_DATE_EFFET_ANTERIEURE",
                    "La version n° " + derniere.get().getNumero() + " du plan prend effet le " + DATE_FR.format(date)
                            + " : une nouvelle version prend effet après cette date"
                            + (date.isAfter(aujourdhui) ? ", ou à cette date pour la remplacer." : "."),
                    Map.of("dateEffetMin", date.toString()));
        }
    }

    /** Une version dont la demande a expiré sans décision ne bloque plus les imports. */
    private void rejeterVersionsExpirees() {
        for (PlanVersionEntity version : versionRepository.findByEtat(EtatPlanVersion.SOUMISE)) {
            if (!circuit.demandeEnAttente(MakerCheckerEntityName.BUDGET_PLAN_CODIFICATION, version.getId())) {
                version.setEtat(EtatPlanVersion.REJETEE);
                version.setMotifRejet("Demande expirée sans décision.");
                versionRepository.saveAndFlush(version);
                log.info("Plan de codification : version {} close, sa demande a expiré.", version.getId());
            }
        }
    }

    /** Pas d'import tant qu'une demande attend sur un élément : ses écarts seraient faux à la validation. */
    private void refuserSiNomenclatureEnAttente() {
        List<MakerCheckerRequestEntity> enAttente = circuit.demandesNonExpirees(MakerCheckerEntityName.BUDGET_NOMENCLATURE);
        if (enAttente.isEmpty()) {
            return;
        }
        List<String> codes = enAttente.stream().map(this::codeVise).sorted().toList();
        throw new ConflitMetierException("NOMENCLATURE_DEMANDES_EN_ATTENTE",
                enAttente.size() + " demande(s) sur la nomenclature attendent leur décision ("
                        + String.join(", ", codes) + ") : tranchez-les avant d'importer un plan.",
                Map.of("codes", codes));
    }

    private String codeVise(MakerCheckerRequestEntity demande) {
        Object code = demande.getPayload() == null ? null : demande.getPayload().get("code");
        if (code != null) {
            return code.toString();
        }
        try {
            return elementRepository.findById(UUID.fromString(demande.getEntityPk()))
                    .map(ElementProgrammatiqueEntity::getCode)
                    .orElse(demande.getEntityPk());
        } catch (IllegalArgumentException e) {
            return demande.getEntityPk();
        }
    }

    /** Le plan clôt la campagne de l'exercice où il entre en vigueur ([PB] § 4.2, étapes 24 et 25). */
    private static UUID exerciceOuvertPar(PlanVersionEntity version) {
        return ExerciceBudgetaireAdapter.identifiantPour(version.getDateEffet().getYear());
    }

    private static ConflitMetierException versionEnAttente() {
        return new ConflitMetierException("PLAN_DEMANDE_EN_ATTENTE",
                "Une version du plan de codification attend déjà sa validation.");
    }

    // ─── Conversions ────────────────────────────────────────────────────────

    private static List<PlanVersionElementEntity> instantane(UUID versionId, List<ElementPlan> plan) {
        return plan.stream()
                .map(e -> PlanVersionElementEntity.builder()
                        .id(UUID.randomUUID())
                        .versionId(versionId)
                        .code(e.code())
                        .niveau(e.niveau())
                        .codeParent(e.codeParent())
                        .libelle(e.libelle())
                        .description(e.description())
                        .responsableId(e.responsableId())
                        .responsableLogin(e.responsableLogin())
                        .ligneFichier(e.ligne())
                        .indicateurs(versStockage(e.indicateurs()))
                        .build())
                .toList();
    }

    static ElementPlan versElementPlan(PlanVersionElementEntity e) {
        return new ElementPlan(e.getCode(), e.getNiveau(), e.getCodeParent(), e.getLibelle(), e.getDescription(),
                e.getResponsableId(), e.getResponsableLogin(),
                e.getIndicateurs().stream()
                        .map(i -> new IndicateurCible(i.getLibelle(), i.getUnite(), i.getCible()))
                        .toList(),
                true, e.getLigneFichier());
    }

    private static List<PlanVersionEcartEntity> ecartsAConserver(UUID versionId, List<EcartPlan> ecarts) {
        List<PlanVersionEcartEntity> entites = new ArrayList<>();
        for (int rang = 0; rang < ecarts.size(); rang++) {
            EcartPlan e = ecarts.get(rang);
            entites.add(PlanVersionEcartEntity.builder()
                    .id(UUID.randomUUID())
                    .versionId(versionId)
                    .rang(rang)
                    .type(e.type())
                    .code(e.code())
                    .niveau(e.niveau())
                    .libelle(e.libelle())
                    .champs(e.champs().stream()
                            .map(c -> new ChampEcart(c.champ(), c.avant(), c.apres()))
                            .collect(Collectors.toCollection(ArrayList::new)))
                    .build());
        }
        return entites;
    }

    private static EcartPlan versEcart(PlanVersionEcartEntity e) {
        return new EcartPlan(e.getType(), e.getCode(), e.getNiveau(), e.getLibelle(),
                e.getChamps().stream().map(c -> new ChampModifie(c.getChamp(), c.getAvant(), c.getApres())).toList());
    }

    private static List<IndicateurElement> versStockage(List<IndicateurCible> indicateurs) {
        return indicateurs.stream()
                .map(i -> new IndicateurElement(i.libelle(), i.unite(), i.cible()))
                .collect(Collectors.toCollection(ArrayList::new));
    }

    // ─── Outils ─────────────────────────────────────────────────────────────

    /** La plus récente des versions validées déjà entrées en vigueur. */
    UUID versionEnVigueur(LocalDate aujourdhui) {
        return versionRepository.findByEtat(EtatPlanVersion.VALIDEE).stream()
                .filter(v -> !v.getDateEffet().isAfter(aujourdhui))
                .max(Comparator.comparing(PlanVersionEntity::getDateEffet))
                .map(PlanVersionEntity::getId)
                .orElse(null);
    }

    static StatutPlanVersion statut(PlanVersionEntity v, UUID enVigueur, LocalDate aujourdhui) {
        return StatutPlanVersion.de(v.getEtat(), v.getDateEffet(), aujourdhui, v.getId().equals(enVigueur));
    }

    PlanVersionEntity trouver(UUID id) {
        return versionRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException(
                        "Aucune version du plan de codification ne porte cet identifiant."));
    }

    private static boolean estUnPdf(byte[] contenu) {
        return contenu.length >= SIGNATURE_PDF.length
                && Arrays.equals(Arrays.copyOf(contenu, SIGNATURE_PDF.length), SIGNATURE_PDF);
    }
}
