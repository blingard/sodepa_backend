package com.sodepa.erp.workflow.application.creation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.notification.application.NotificationService;
import com.sodepa.erp.notification.application.SendNotificationInput;
import com.sodepa.erp.notification.infrastructure.entities.CanalNotification;
import com.sodepa.erp.share.MinioService;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.workflow.application.ChampsModifiables;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowEtapeDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowInstanceEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowOperationEnAttenteEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowOperationEnAttenteEntity.Nature;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowOperationEnAttenteEntity.Statut;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowTaskEntity;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowOperationEnAttenteRepository;
import com.sodepa.erp.workflow.presentation.responses.ChampModifiableResponse;
import com.sodepa.erp.workflow.presentation.responses.ChampModifiableResponse.TypeChamp;
import com.sodepa.erp.workflow.presentation.responses.FormulaireCreationResponse;
import com.sodepa.erp.workflow.presentation.responses.OperationEnAttenteResponse;
import com.sodepa.erp.workflow.presentation.responses.OptionReferenceResponse;
import jakarta.persistence.EntityManager;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PersistenceContext;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.time.Instant;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.SignalementDoublon;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Ce qu'un circuit écrira à sa fin : les entités que ses valeurs saisissent
 * aux étapes de création, et les champs qu'ils modifient sur l'entité du
 * circuit.
 *
 * <p>Tout est contrôlé à la saisie, puis de nouveau à l'approbation finale, où
 * tout s'écrit dans l'ordre des étapes et dans la transaction de la décision :
 * au moindre échec, rien n'est écrit et l'approbation est refusée. Un circuit
 * d'essai vérifie sans rien écrire ; un circuit rejeté abandonne tout.</p>
 */
@Slf4j
@Service
public class OperationsEnAttente {

    private static final int MAX_OPTIONS = 50;

    private final WorkflowOperationEnAttenteRepository repository;
    private final CatalogueEntitesCircuit catalogue;
    private final ObjectMapper objectMapper;
    private final Validator validator;
    private final MinioService minioService;
    private final NotificationService notificationService;
    private final UserRepository userRepository;
    private final ObjectProvider<ChampsDocumentGed> champsGed;
    private final ControleCreation controleCreation;

    /** Clé, dans une saisie, du motif qui maintient une création malgré un doublon probable. */
    public static final String MOTIF_DOUBLON = "_motifDoublon";

    @PersistenceContext
    private EntityManager entityManager;

    public OperationsEnAttente(WorkflowOperationEnAttenteRepository repository, CatalogueEntitesCircuit catalogue,
                               ObjectMapper objectMapper, Validator validator, MinioService minioService,
                               NotificationService notificationService, UserRepository userRepository,
                               ObjectProvider<ChampsDocumentGed> champsGed, ControleCreation controleCreation) {
        this.repository = repository;
        this.catalogue = catalogue;
        this.objectMapper = objectMapper;
        this.validator = validator;
        this.minioService = minioService;
        this.notificationService = notificationService;
        this.userRepository = userRepository;
        this.champsGed = champsGed;
        this.controleCreation = controleCreation;
    }

    // ─── Description des champs ──────────────────────────────────────────────

    /** Champs du formulaire de création d'un type ; vide si aucun module ne sait le créer. */
    public List<ChampModifiableResponse> champsCreation(String type) {
        Class<?> entiteJpa = catalogue.classeJpa(type).orElse(null);
        return catalogue.createur(type)
                .map(c -> DescripteurChamps.pourFormulaire(c.formulaire(), c.references(), c.champsIgnores(), entiteJpa))
                .orElse(List.of());
    }

    /**
     * Champs qu'une étape peut demander de modifier sur l'entité du circuit :
     * ceux de son entité JPA, ceux du schéma des documents pour la GED ;
     * aucun pour une opération métier (liste libre).
     */
    public List<ChampModifiableResponse> champsModification(String entite, UUID circuitId) {
        String code = CatalogueEntitesCircuit.normaliser(entite);
        if (CatalogueEntitesCircuit.DOCUMENT_GED.equals(code)) {
            ChampsDocumentGed ged = champsGed.getIfAvailable();
            return ged != null && circuitId != null ? ged.champsDuCircuit(circuitId) : List.of();
        }
        return catalogue.classeJpa(code)
                .map(classe -> DescripteurChamps.pourEntite(classe, catalogue::typePourClasse, referencesDu(code)))
                .orElse(List.of());
    }

    /**
     * Champs qui désignent une entité sur ce type : ceux que déclare son
     * créateur, puis ceux marqués {@link ReferenceCircuit} sur son entité JPA.
     */
    private Map<String, ReferenceCible> referencesDu(String type) {
        Map<String, ReferenceCible> references = new LinkedHashMap<>();
        catalogue.classeJpa(type).map(DescripteurChamps::referencesAnnotees).ifPresent(references::putAll);
        catalogue.createur(type).map(CreateurEntite::references).ifPresent(references::putAll);
        return references;
    }

    /** Formulaire qu'un valideur remplit à une étape de création, avec ce qu'il a déjà saisi. */
    public Optional<FormulaireCreationResponse> formulaire(WorkflowTaskEntity tache) {
        WorkflowEtapeDefinitionEntity etape = tache.getEtapeDefinition();
        if (etape == null || etape.getEntiteACreer() == null) {
            return Optional.empty();
        }
        Map<String, Object> dejaSaisi = creationDeLEtape(tache.getWorkflowInstance().getId(), etape.getId())
                .map(WorkflowOperationEnAttenteEntity::getDonnees)
                .orElse(Map.of());
        List<ChampModifiableResponse> champs = champsDeLEtape(etape, tache.getWorkflowInstance()).stream()
                .map(c -> c.verrouille() || !dejaSaisi.containsKey(c.cle()) ? c : c.avecValeur(dejaSaisi.get(c.cle())))
                .toList();
        return Optional.of(new FormulaireCreationResponse(etape.getEntiteACreer(),
                catalogue.libelle(etape.getEntiteACreer()), champs));
    }

    /**
     * Champs d'une étape de création : ceux du formulaire, plus ceux que
     * l'administrateur rend obligatoires ; le lien vers l'entité du circuit est
     * imposé.
     */
    public List<ChampModifiableResponse> champsDeLEtape(WorkflowEtapeDefinitionEntity etape, WorkflowInstanceEntity instance) {
        String type = etape.getEntiteACreer();
        Set<String> enPlus = etape.getChampsCreationObligatoires() != null
                ? Set.copyOf(etape.getChampsCreationObligatoires()) : Set.of();
        Map<String, ReferenceCible> references = referencesDu(type);
        String entiteDuCircuit = CatalogueEntitesCircuit.normaliser(instance.getEntityName());
        Set<String> saisis = etape.getChampsCreationSaisis() != null
                ? Set.copyOf(etape.getChampsCreationSaisis()) : null;
        return champsCreation(type).stream()
                .map(c -> enPlus.contains(c.cle()) ? c.rendreObligatoire() : c)
                .map(c -> {
                    ReferenceCible ref = references.get(c.cle());
                    boolean versLeCircuit = ref != null && ref.cle() == ReferenceCible.Cle.ID
                            && ref.type().equalsIgnoreCase(entiteDuCircuit) && instance.getEntityId() != null;
                    return versLeCircuit ? c.verrouiller(instance.getEntityId()) : c;
                })
                // Le valideur ne saisit que les champs retenus, et toujours ceux qu'impose le formulaire.
                .filter(c -> saisis == null || saisis.contains(c.cle()) || c.obligatoire() || c.verrouille())
                .toList();
    }

    // ─── Saisie ──────────────────────────────────────────────────────────────

    /**
     * Le valeur d'une étape de création approuve : sa saisie est contrôlée,
     * puis mise en attente avec ses fichiers. Une nouvelle saisie à la même
     * étape remplace la précédente.
     */
    public void enregistrerCreation(WorkflowTaskEntity tache, Map<String, Object> donnees,
                                    Map<String, MultipartFile> fichiers, UUID auteurId, String auteurNom) {
        WorkflowEtapeDefinitionEntity etape = tache.getEtapeDefinition();
        WorkflowInstanceEntity instance = tache.getWorkflowInstance();
        String type = etape.getEntiteACreer();
        if (!catalogue.estCreable(type)) {
            throw new ConflitMetierException("ENTITE_NON_CREABLE",
                    "Aucun module ne sait créer « " + catalogue.libelle(type) + " » : cette étape ne peut pas aboutir.");
        }
        List<ChampModifiableResponse> champs = champsDeLEtape(etape, instance);
        Optional<WorkflowOperationEnAttenteEntity> precedente = creationDeLEtape(instance.getId(), etape.getId());
        Map<String, MultipartFile> deposes = fichiersDuChamp(fichiers, null);
        Set<String> presents = new LinkedHashSet<>(deposes.keySet());
        precedente.map(WorkflowOperationEnAttenteEntity::getFichiers).ifPresent(f -> presents.addAll(f.keySet()));
        Map<String, Object> sansMotif = new LinkedHashMap<>(donnees != null ? donnees : Map.of());
        String motif = motifDe(sansMotif);
        Map<String, Object> saisie = imposerVerrouilles(champs, sansMotif);
        Object formulaire = verifier(type, champs, saisie, presents, verrouilles(champs));
        UUID operationId = precedente.map(WorkflowOperationEnAttenteEntity::getId).orElseGet(UUID::randomUUID);
        SignalementDoublon doublon = controlerDoublon(type, formulaire, motif, operationId);

        WorkflowOperationEnAttenteEntity op = precedente.orElseGet(() -> WorkflowOperationEnAttenteEntity.builder()
                .id(operationId)
                .workflowInstance(instance)
                .etapeDefinition(etape)
                .ordreEtape(etape.getOrdre())
                .nature(Nature.CREATION)
                .typeEntite(CatalogueEntitesCircuit.normaliser(type))
                .statut(Statut.EN_ATTENTE)
                .build());
        op.setDonnees(new LinkedHashMap<>(saisie));
        retenir(op, doublon);
        op.setFichiers(deposer(instance.getId(), op.getId(), deposes, op.getFichiers()));
        op.setSaisiParId(auteurId);
        op.setSaisiParNom(auteurNom);
        op.setDateSaisie(Instant.now());
        repository.save(op);
    }

    /**
     * L'initiateur, à qui le dossier revient pour correction, corrige les
     * entités en attente. Les fichiers arrivent sous le nom {@code <idOperation>.<champ>}.
     */
    public void corriger(WorkflowInstanceEntity instance, Map<UUID, Map<String, Object>> corrections,
                         Map<String, MultipartFile> fichiers) {
        Map<UUID, Map<String, Object>> parOperation = corrections != null ? corrections : Map.of();
        Set<UUID> concernees = new LinkedHashSet<>(parOperation.keySet());
        fichiers.keySet().stream()
                .map(nom -> nom.contains(".") ? nom.substring(0, nom.indexOf('.')) : nom)
                .map(OperationsEnAttente::uuid)
                .filter(Objects::nonNull)
                .forEach(concernees::add);
        for (UUID id : concernees) {
            WorkflowOperationEnAttenteEntity op = repository.findById(id)
                    .filter(o -> o.getWorkflowInstance().getId().equals(instance.getId()))
                    .filter(o -> o.getNature() == Nature.CREATION && o.getStatut() == Statut.EN_ATTENTE)
                    .orElseThrow(() -> new RequeteInvalideException("OPERATION_INCONNUE",
                            "Cette saisie n'est pas en attente sur ce dossier : " + id + "."));
            List<ChampModifiableResponse> champs = champsDeLEtape(op.getEtapeDefinition(), instance);
            Map<String, Object> donnees = new LinkedHashMap<>(op.getDonnees() != null ? op.getDonnees() : Map.of());
            donnees.putAll(parOperation.getOrDefault(id, Map.of()));
            String motif = motifDe(donnees);
            donnees = imposerVerrouilles(champs, donnees);
            Map<String, MultipartFile> deposes = fichiersDuChamp(fichiers, id.toString());
            Set<String> presents = new LinkedHashSet<>(deposes.keySet());
            if (op.getFichiers() != null) {
                presents.addAll(op.getFichiers().keySet());
            }
            Object formulaire = verifier(op.getTypeEntite(), champs, donnees, presents, verrouilles(champs));
            retenir(op, controlerDoublon(op.getTypeEntite(), formulaire,
                    motif != null ? motif : op.getMotifDoublon(), op.getId()));
            op.setDonnees(donnees);
            op.setFichiers(deposer(instance.getId(), op.getId(), deposes, op.getFichiers()));
            repository.save(op);
        }
    }

    /**
     * Champs modifiés par un valideur : ceux de l'entité JPA du circuit
     * attendent la fin du circuit pour s'écrire sur l'entité ; les autres
     * (opération métier, champs propres au module) sont rendus tels quels.
     *
     * @return les champs qui ne sont pas des champs de l'entité JPA
     */
    public Map<String, Object> enregistrerModifications(WorkflowTaskEntity tache, Map<String, Object> champs,
                                                        UUID auteurId, String auteurNom) {
        if (champs == null || champs.isEmpty()) {
            return champs;
        }
        WorkflowInstanceEntity instance = tache.getWorkflowInstance();
        Optional<Class<?>> classe = catalogue.classeJpa(instance.getEntityName());
        if (classe.isEmpty()) {
            return champs;
        }
        Map<String, Object> surEntite = new LinkedHashMap<>();
        Map<String, Object> reste = new LinkedHashMap<>();
        champs.forEach((cle, valeur) -> {
            if (DescripteurChamps.champModifiable(classe.get(), cle).isPresent()) {
                surEntite.put(cle, valeur);
            } else {
                reste.put(cle, valeur);
            }
        });
        if (surEntite.isEmpty()) {
            return champs;
        }
        surEntite.forEach((cle, valeur) -> convertirPourChamp(classe.get(), cle, valeur));
        controlerModification(instance.getEntityName(), surEntite);
        // Champ simple qui désigne une entité (identifiant, code) : elle doit exister,
        // comme à la création. Une relation JPA l'est déjà par sa conversion.
        exigerReferencesExistantes(instance.getEntityName(),
                champsModification(instance.getEntityName(), null).stream()
                        .filter(c -> c.type() == TypeChamp.REFERENCE && !estRelation(classe.get(), c.cle()))
                        .toList(),
                surEntite, Set.of());

        WorkflowEtapeDefinitionEntity etape = tache.getEtapeDefinition();
        WorkflowOperationEnAttenteEntity op = repository
                .findByWorkflowInstanceIdOrderByOrdreEtapeAscDateSaisieAsc(instance.getId()).stream()
                .filter(o -> o.getNature() == Nature.MODIFICATION && o.getStatut() == Statut.EN_ATTENTE)
                .filter(o -> o.getEtapeDefinition() != null && o.getEtapeDefinition().getId().equals(etape.getId()))
                .findFirst()
                .orElseGet(() -> WorkflowOperationEnAttenteEntity.builder()
                        .id(UUID.randomUUID())
                        .workflowInstance(instance)
                        .etapeDefinition(etape)
                        .ordreEtape(etape.getOrdre())
                        .nature(Nature.MODIFICATION)
                        .typeEntite(CatalogueEntitesCircuit.normaliser(instance.getEntityName()))
                        .statut(Statut.EN_ATTENTE)
                        .donnees(new LinkedHashMap<>())
                        .build());
        Map<String, Object> donnees = new LinkedHashMap<>(op.getDonnees() != null ? op.getDonnees() : Map.of());
        donnees.putAll(surEntite);
        op.setDonnees(donnees);
        op.setSaisiParId(auteurId);
        op.setSaisiParNom(auteurNom);
        op.setDateSaisie(Instant.now());
        repository.save(op);
        return reste;
    }

    // ─── Fin du circuit ──────────────────────────────────────────────────────

    /**
     * Approbation finale : écrit tout ce qui attend, dans l'ordre des étapes.
     * Au moindre échec, lève une exception qui annule la décision entière.
     *
     * @param checkerId compte qui approuve en dernier : il ne peut pas avoir saisi une entité créée
     * @param essai     circuit d'essai : tout est vérifié, rien n'est écrit
     */
    public void executer(WorkflowInstanceEntity instance, UUID checkerId, boolean essai) {
        List<WorkflowOperationEnAttenteEntity> operations = enAttente(instance.getId());
        if (operations.isEmpty()) {
            return;
        }
        List<String> fichiersAJeter = new ArrayList<>();
        List<WorkflowOperationEnAttenteEntity> creees = new ArrayList<>();
        for (WorkflowOperationEnAttenteEntity op : operations) {
            try {
                if (op.getNature() == Nature.CREATION) {
                    executerCreation(instance, op, checkerId, essai);
                    if (!essai) {
                        creees.add(op);
                    }
                } else if (!essai) {
                    Map<String, Object> donnees = new LinkedHashMap<>(op.getDonnees() != null ? op.getDonnees() : Map.of());
                    controlerModification(instance.getEntityName(), donnees);
                    ecrireSurEntite(instance, donnees);
                    op.setEntiteId(instance.getEntityId());
                }
            } catch (ApiException e) {
                throw new ConflitMetierException(e.getCode() != null ? e.getCode() : "OPERATION_IMPOSSIBLE",
                        echec(op) + e.getMessage());
            } catch (RuntimeException e) {
                log.warn("Circuit {} : opération {} impossible", instance.getId(), op.getId(), e);
                throw new ConflitMetierException("OPERATION_IMPOSSIBLE", echec(op) + messageLisible(e));
            }
            op.setStatut(essai ? Statut.SIMULEE : Statut.EXECUTEE);
            op.setDateExecution(Instant.now());
            objetsDe(op).forEach(fichiersAJeter::add);
            repository.save(op);
        }
        apresValidation(() -> {
            jeter(fichiersAJeter);
            notifier(instance, creees);
        });
    }

    private void executerCreation(WorkflowInstanceEntity instance, WorkflowOperationEnAttenteEntity op,
                                  UUID checkerId, boolean essai) {
        CreateurEntite<Object> createur = catalogue.createur(op.getTypeEntite())
                .orElseThrow(() -> new ConflitMetierException("ENTITE_NON_CREABLE",
                        "Aucun module ne sait plus créer ce type d'entité."));
        List<ChampModifiableResponse> champs = champsDeLEtape(op.getEtapeDefinition(), instance);
        Set<String> presents = op.getFichiers() != null ? op.getFichiers().keySet() : Set.of();
        Map<String, Object> donnees = imposerVerrouilles(champs, op.getDonnees());
        Object formulaire = verifier(op.getTypeEntite(), champs, donnees, presents, Set.of());
        if (essai) {
            return;
        }
        if (checkerId != null && checkerId.equals(op.getSaisiParId())) {
            throw new ConflitMetierException("QUATRE_YEUX",
                    "Vous avez saisi cette entité : un autre valideur doit approuver le circuit en dernier.");
        }
        ContexteCreation contexte = new ContexteCreation(instance.getId(), op.getSaisiParId(), checkerId,
                relireFichiers(op));
        String id = createur.creer(formulaire, contexte);
        op.setEntiteId(id);
        entityManager.flush();
    }

    /**
     * Circuit qui n'aboutit pas (rejet, quorum devenu impossible) : rien de ce
     * qui attend ne sera écrit, et les fichiers déposés aux saisies (pièce d'un
     * PV de réception…) quittent MinIO une fois la décision validée. Toute
     * autre fin sans succès (annulation, expiration, si elles apparaissent)
     * doit passer par ici.
     */
    public void abandonner(WorkflowInstanceEntity instance) {
        List<String> fichiersAJeter = new ArrayList<>();
        for (WorkflowOperationEnAttenteEntity op : enAttente(instance.getId())) {
            op.setStatut(Statut.ABANDONNEE);
            op.setDateExecution(Instant.now());
            objetsDe(op).forEach(fichiersAJeter::add);
            repository.save(op);
        }
        apresValidation(() -> jeter(fichiersAJeter));
    }

    // ─── Vues ────────────────────────────────────────────────────────────────

    /**
     * Ce qu'un dossier écrira, ou a écrit, à sa fin.
     *
     * @param corrigeables joindre la description des champs aux entités encore en attente
     */
    public List<OperationEnAttenteResponse> vue(WorkflowInstanceEntity instance, boolean corrigeables) {
        return repository.findByWorkflowInstanceIdOrderByOrdreEtapeAscDateSaisieAsc(instance.getId()).stream()
                .map(op -> vue(instance, op, corrigeables))
                .toList();
    }

    private OperationEnAttenteResponse vue(WorkflowInstanceEntity instance, WorkflowOperationEnAttenteEntity op,
                                           boolean corrigeables) {
        boolean creation = op.getNature() == Nature.CREATION;
        List<ChampModifiableResponse> champs = creation && op.getEtapeDefinition() != null
                ? champsDeLEtape(op.getEtapeDefinition(), instance)
                : champsModification(op.getTypeEntite(), null);
        Map<String, ChampModifiableResponse> parCle = champs.stream()
                .collect(Collectors.toMap(ChampModifiableResponse::cle, c -> c, (a, b) -> a, LinkedHashMap::new));
        Map<String, Object> donnees = op.getDonnees() != null ? op.getDonnees() : Map.of();
        List<OperationEnAttenteResponse.Valeur> valeurs = donnees.entrySet().stream()
                .map(e -> {
                    ChampModifiableResponse champ = parCle.get(e.getKey());
                    return new OperationEnAttenteResponse.Valeur(e.getKey(),
                            champ != null ? champ.libelle() : ChampsModifiables.libelle(e.getKey()), e.getValue(),
                            affichage(op.getTypeEntite(), champ, e.getValue()));
                })
                .toList();
        List<OperationEnAttenteResponse.Fichier> fichiers = op.getFichiers() == null ? List.of()
                : op.getFichiers().entrySet().stream()
                        .map(e -> new OperationEnAttenteResponse.Fichier(e.getKey(),
                                Objects.toString(e.getValue().get("nom"), null),
                                e.getValue().get("taille") instanceof Number n ? n.longValue() : null))
                        .toList();
        List<ChampModifiableResponse> corrigibles = corrigeables && creation && op.getStatut() == Statut.EN_ATTENTE
                ? champs.stream().map(c -> c.verrouille() ? c : c.avecValeur(donnees.get(c.cle()))).toList()
                : List.of();
        WorkflowEtapeDefinitionEntity etape = op.getEtapeDefinition();
        return new OperationEnAttenteResponse(op.getId(), op.getNature().name(), op.getTypeEntite(),
                catalogue.libelle(op.getTypeEntite()), op.getOrdreEtape(), etape != null ? etape.getIntitule() : null,
                valeurs, fichiers, op.getSaisiParNom(), op.getDateSaisie(), op.getStatut().name(), op.getEntiteId(),
                op.getMessage(), corrigibles, op.getMotifDoublon(),
                op.getRessemblances() != null ? op.getRessemblances() : List.of());
    }

    private String affichage(String type, ChampModifiableResponse champ, Object valeur) {
        if (valeur == null) {
            return null;
        }
        if (champ != null && champ.type() == TypeChamp.REFERENCE && champ.reference() != null) {
            ReferenceCible.Cle cle = Optional.ofNullable(referencesDu(type).get(champ.cle()))
                    .map(ReferenceCible::cle).orElse(ReferenceCible.Cle.ID);
            return catalogue.references(champ.reference())
                    .flatMap(f -> f.trouver(valeur.toString(), cle))
                    .map(OptionReference::libelle)
                    .orElse(valeur.toString());
        }
        return valeur.toString();
    }

    /** Entités d'un type, pour une liste avec recherche. */
    public List<OptionReferenceResponse> rechercher(String type, ReferenceCible.Cle cle, String recherche) {
        FournisseurReferences fournisseur = catalogue.references(type)
                .orElseThrow(() -> new RequeteInvalideException("LISTE_INCONNUE",
                        "Aucune liste n'est disponible pour « " + catalogue.libelle(type) + " »."));
        return fournisseur.rechercher(recherche != null ? recherche.trim() : "", MAX_OPTIONS).stream()
                .map(o -> new OptionReferenceResponse(o.valeur(cle), o.code(), o.libelle()))
                .toList();
    }

    /** Ce que retient un champ qui désigne une entité de ce type, d'après le créateur du type saisi. */
    public ReferenceCible.Cle cleDeReference(String typeSaisi, String champ) {
        return Optional.ofNullable(referencesDu(typeSaisi).get(champ)).map(ReferenceCible::cle)
                .orElse(ReferenceCible.Cle.ID);
    }

    public List<WorkflowOperationEnAttenteEntity> enAttente(UUID instanceId) {
        return repository.findByWorkflowInstanceIdOrderByOrdreEtapeAscDateSaisieAsc(instanceId).stream()
                .filter(o -> o.getStatut() == Statut.EN_ATTENTE)
                .toList();
    }

    // ─── Contrôles ───────────────────────────────────────────────────────────

    /**
     * Contrôle une saisie de création : champs connus, obligatoires présents,
     * valeurs conformes, annotations du formulaire, entités désignées
     * existantes, règles du module.
     *
     * @param sansControleDExistence champs dont l'entité désignée peut ne pas exister encore
     * @return le formulaire rempli
     */
    Object verifier(String type, List<ChampModifiableResponse> champs, Map<String, Object> donnees,
                    Set<String> fichiersPresents, Set<String> sansControleDExistence) {
        CreateurEntite<Object> createur = catalogue.createur(type)
                .orElseThrow(() -> new ConflitMetierException("ENTITE_NON_CREABLE",
                        "Aucun module ne sait créer « " + catalogue.libelle(type) + " »."));
        Map<String, ChampModifiableResponse> parCle = champs.stream()
                .collect(Collectors.toMap(ChampModifiableResponse::cle, c -> c, (a, b) -> a, LinkedHashMap::new));
        List<String> inconnus = donnees.keySet().stream()
                .filter(k -> !parCle.containsKey(k) || parCle.get(k).type() == TypeChamp.FICHIER)
                .toList();
        if (!inconnus.isEmpty()) {
            throw new RequeteInvalideException("CHAMP_INCONNU",
                    "Ces champs n'appartiennent pas à « " + catalogue.libelle(type) + " » : "
                            + String.join(", ", inconnus) + ".");
        }
        List<String> fichiersManquants = champs.stream()
                .filter(c -> c.type() == TypeChamp.FICHIER && c.obligatoire() && !fichiersPresents.contains(c.cle()))
                .map(ChampModifiableResponse::libelle)
                .toList();
        if (!fichiersManquants.isEmpty()) {
            throw new RequeteInvalideException("FICHIER_OBLIGATOIRE",
                    "Joignez avant d'approuver : " + String.join(", ", fichiersManquants) + ".");
        }
        ChampsModifiables.exigerConformes(
                champs.stream().filter(c -> c.type() != TypeChamp.FICHIER).toList(), donnees);

        Object formulaire;
        try {
            formulaire = objectMapper.convertValue(normaliser(donnees, parCle), createur.formulaire());
        } catch (IllegalArgumentException e) {
            throw new RequeteInvalideException("CHAMP_TYPE_INVALIDE",
                    "Une valeur saisie n'a pas la forme attendue : " + messageLisible(e));
        }
        Set<String> champsFichier = champs.stream().filter(c -> c.type() == TypeChamp.FICHIER)
                .map(ChampModifiableResponse::cle).collect(Collectors.toSet());
        List<String> violations = validator.validate(formulaire).stream()
                .filter(v -> !champsFichier.contains(racine(v)))
                .map(v -> libelleDe(parCle, racine(v)) + " : " + v.getMessage())
                .sorted()
                .toList();
        if (!violations.isEmpty()) {
            throw new RequeteInvalideException("FORMULAIRE_INVALIDE",
                    "Saisie incomplète ou invalide — " + String.join(" ; ", violations) + ".");
        }
        exigerReferencesExistantes(type, champs, donnees, sansControleDExistence);
        RegleDeCreation<Object> regle = createur.regle();
        if (regle != null) {
            controleCreation.exigerSansDoublon(regle, formulaire);
        } else {
            createur.verifier(formulaire);
        }
        return formulaire;
    }

    /**
     * Chaque champ {@code REFERENCE} renseigné désigne une entité existante de
     * son type. Un type peut refuser comme sa création directe (code et champ
     * du module) ; sinon, refus générique {@code REFERENCE_INTROUVABLE}.
     *
     * @param type type saisi ou modifié, dont le créateur dit ce que retient chaque champ (identifiant ou code)
     */
    private void exigerReferencesExistantes(String type, List<ChampModifiableResponse> champs,
                                            Map<String, Object> donnees, Set<String> sansControleDExistence) {
        for (ChampModifiableResponse champ : champs) {
            Object valeur = donnees.get(champ.cle());
            if (champ.type() != TypeChamp.REFERENCE || ChampsModifiables.estVide(valeur)
                    || sansControleDExistence.contains(champ.cle())) {
                continue;
            }
            ReferenceCible.Cle cle = cleDeReference(type, champ.cle());
            Optional<FournisseurReferences> fournisseur = catalogue.references(champ.reference());
            boolean existe = fournisseur.flatMap(f -> f.trouver(valeur.toString(), cle)).isPresent();
            if (!existe) {
                Optional<com.sodepa.erp.share.doublons.Constat> propre =
                        fournisseur.flatMap(f -> f.refusIntrouvable(champ.cle(), valeur.toString()));
                if (propre.isPresent()) {
                    throw new com.sodepa.erp.share.doublons.CreationContesteeException(
                            new com.sodepa.erp.share.doublons.VerificationCreation(List.of(propre.get())));
                }
                throw new RequeteInvalideException("REFERENCE_INTROUVABLE",
                        champ.libelle() + " : « " + valeur + " » n'existe pas (ou plus).");
            }
        }
    }

    /**
     * Doublons d'une saisie : en base, dans les demandes et les autres saisies
     * en attente. Un doublon probable se maintient avec un motif.
     */
    private SignalementDoublon controlerDoublon(String type, Object formulaire, String motif, UUID saisie) {
        RegleDeCreation<Object> regle = catalogue.createur(type).map(CreateurEntite::regle).orElse(null);
        return regle == null ? SignalementDoublon.AUCUN : controleCreation.exiger(regle, formulaire, motif, saisie);
    }

    private void retenir(WorkflowOperationEnAttenteEntity op, SignalementDoublon doublon) {
        op.setCleDoublon(doublon.cle());
        op.setMotifDoublon(doublon.motif());
        op.setRessemblances(doublon.confirme()
                ? doublon.ressemblances().stream()
                        .map(r -> objectMapper.convertValue(r, new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {}))
                        .toList()
                : null);
    }

    /** Retire le motif de doublon d'une saisie, où il n'est pas un champ de l'entité. */
    private static String motifDe(Map<String, Object> donnees) {
        Object motif = donnees.remove(MOTIF_DOUBLON);
        return motif == null || motif.toString().isBlank() ? null : motif.toString().strip();
    }

    private static String racine(ConstraintViolation<?> v) {
        String chemin = v.getPropertyPath().toString();
        int fin = chemin.indexOf('.');
        return fin > 0 ? chemin.substring(0, fin) : chemin;
    }

    private static String libelleDe(Map<String, ChampModifiableResponse> parCle, String cle) {
        ChampModifiableResponse c = parCle.get(cle);
        return c != null ? c.libelle() : ChampsModifiables.libelle(cle);
    }

    /** Valeurs prêtes pour la conversion : nombres saisis avec une virgule, textes vides retirés. */
    private static Map<String, Object> normaliser(Map<String, Object> donnees, Map<String, ChampModifiableResponse> parCle) {
        Map<String, Object> resultat = new LinkedHashMap<>();
        donnees.forEach((cle, valeur) -> {
            if (ChampsModifiables.estVide(valeur)) {
                return;
            }
            ChampModifiableResponse champ = parCle.get(cle);
            if (champ != null && champ.type() == TypeChamp.NOMBRE && valeur instanceof String s) {
                resultat.put(cle, s.trim().replace(',', '.'));
            } else {
                resultat.put(cle, valeur);
            }
        });
        return resultat;
    }

    private static Map<String, Object> imposerVerrouilles(List<ChampModifiableResponse> champs, Map<String, Object> donnees) {
        Map<String, Object> resultat = new LinkedHashMap<>(donnees != null ? donnees : Map.of());
        champs.stream().filter(ChampModifiableResponse::verrouille)
                .forEach(c -> resultat.put(c.cle(), c.valeurActuelle()));
        return resultat;
    }

    /** L'entité du circuit n'existe peut-être pas encore à la saisie : son lien n'est contrôlé qu'à la fin. */
    private static Set<String> verrouilles(List<ChampModifiableResponse> champs) {
        return champs.stream().filter(ChampModifiableResponse::verrouille).map(ChampModifiableResponse::cle)
                .collect(Collectors.toSet());
    }

    /** Règles du module sur les champs modifiés d'une entité existante (imputation…), valeurs réécrites sur place. */
    private void controlerModification(String type, Map<String, Object> champs) {
        catalogue.createur(type).ifPresent(c -> c.controlerModification(champs));
    }

    // ─── Écriture sur l'entité du circuit ────────────────────────────────────

    private void ecrireSurEntite(WorkflowInstanceEntity instance, Map<String, Object> champs) {
        Class<?> classe = catalogue.classeJpa(instance.getEntityName())
                .orElseThrow(() -> new ConflitMetierException("ENTITE_INCONNUE",
                        "Le type « " + instance.getEntityName() + " » ne se modifie pas par un circuit."));
        Object entite = entityManager.find(classe, identifiant(classe, instance.getEntityId()));
        if (entite == null) {
            throw new ConflitMetierException("ENTITE_INTROUVABLE",
                    "L'entité de ce dossier n'existe pas : ses champs ne peuvent pas être modifiés.");
        }
        for (Map.Entry<String, Object> e : (champs != null ? champs : Map.<String, Object>of()).entrySet()) {
            Field champ = DescripteurChamps.champModifiable(classe, e.getKey())
                    .orElseThrow(() -> new RequeteInvalideException("CHAMP_NON_MODIFIABLE",
                            ChampsModifiables.libelle(e.getKey()) + " ne se modifie pas par un circuit."));
            Object valeur = convertirPourChamp(classe, e.getKey(), e.getValue());
            if (valeur == null && champ.getType().isPrimitive()) {
                continue;
            }
            try {
                champ.setAccessible(true);
                champ.set(entite, valeur);
            } catch (IllegalAccessException ex) {
                throw new IllegalStateException("Champ inaccessible : " + e.getKey(), ex);
            }
        }
        List<String> violations = validator.validate(entite).stream()
                .map(v -> ChampsModifiables.libelle(racine(v)) + " : " + v.getMessage())
                .sorted()
                .toList();
        if (!violations.isEmpty()) {
            throw new RequeteInvalideException("ENTITE_INVALIDE", String.join(" ; ", violations) + ".");
        }
        entityManager.flush();
    }

    /** Valeur convertie au type du champ JPA ; une relation se résout en l'entité désignée. */
    private Object convertirPourChamp(Class<?> classe, String nom, Object valeur) {
        Field champ = DescripteurChamps.champModifiable(classe, nom)
                .orElseThrow(() -> new RequeteInvalideException("CHAMP_NON_MODIFIABLE",
                        ChampsModifiables.libelle(nom) + " ne se modifie pas par un circuit."));
        if (ChampsModifiables.estVide(valeur)) {
            return null;
        }
        try {
            if (champ.isAnnotationPresent(ManyToOne.class) || champ.isAnnotationPresent(OneToOne.class)) {
                Object cible = entityManager.find(champ.getType(), identifiant(champ.getType(), valeur.toString()));
                if (cible == null) {
                    throw new RequeteInvalideException("REFERENCE_INTROUVABLE",
                            ChampsModifiables.libelle(nom) + " : « " + valeur + " » n'existe pas (ou plus).");
                }
                return cible;
            }
            Object brut = valeur instanceof String s && DescripteurChamps.typeSimple(champ.getType()) == TypeChamp.NOMBRE
                    ? s.trim().replace(',', '.') : valeur;
            return objectMapper.convertValue(brut, champ.getType());
        } catch (IllegalArgumentException e) {
            throw new RequeteInvalideException("CHAMP_TYPE_INVALIDE",
                    ChampsModifiables.libelle(nom) + " : valeur non conforme (« " + valeur + " »).");
        }
    }

    private static boolean estRelation(Class<?> classe, String nom) {
        return DescripteurChamps.champModifiable(classe, nom)
                .map(f -> f.isAnnotationPresent(ManyToOne.class) || f.isAnnotationPresent(OneToOne.class))
                .orElse(false);
    }

    private Object identifiant(Class<?> classe, String valeur) {
        Class<?> typeId = entityManager.getMetamodel().entity(classe).getIdType().getJavaType();
        return objectMapper.convertValue(valeur, typeId);
    }

    // ─── Fichiers ────────────────────────────────────────────────────────────

    /** Fichiers d'un dépôt : ceux nommés {@code <prefixe>.<champ>}, ou sans préfixe. */
    private static Map<String, MultipartFile> fichiersDuChamp(Map<String, MultipartFile> fichiers, String prefixe) {
        Map<String, MultipartFile> resultat = new LinkedHashMap<>();
        if (fichiers == null) {
            return resultat;
        }
        fichiers.forEach((nom, fichier) -> {
            if (fichier == null || fichier.isEmpty()) {
                return;
            }
            if (prefixe == null && !nom.contains(".")) {
                resultat.put(nom, fichier);
            } else if (prefixe != null && nom.startsWith(prefixe + ".")) {
                resultat.put(nom.substring(prefixe.length() + 1), fichier);
            }
        });
        return resultat;
    }

    /**
     * Dépose les fichiers en zone d'attente ; un fichier remplacé sera jeté
     * après la décision. Si la transaction de la saisie est annulée (refus
     * d'une étape suivante, erreur d'écriture), les fichiers déposés ici sont
     * retirés : aucune saisie ne les porte plus.
     */
    private Map<String, Map<String, Object>> deposer(UUID instanceId, UUID operationId, Map<String, MultipartFile> deposes,
                                                     Map<String, Map<String, Object>> existants) {
        Map<String, Map<String, Object>> resultat = new LinkedHashMap<>(existants != null ? existants : Map.of());
        List<String> remplaces = new ArrayList<>();
        List<String> deposesIci = new ArrayList<>();
        deposes.forEach((champ, fichier) -> {
            String nom = nomSur(fichier.getOriginalFilename());
            String objet = "workflows/" + instanceId + "/en-attente/" + operationId + "/" + champ + "_"
                    + System.currentTimeMillis() + "_" + nom;
            minioService.uploadFile(fichier, objet);
            deposesIci.add(objet);
            Map<String, Object> ancien = resultat.get(champ);
            if (ancien != null && ancien.get("objet") != null) {
                remplaces.add(ancien.get("objet").toString());
            }
            Map<String, Object> description = new HashMap<>();
            description.put("objet", objet);
            description.put("nom", fichier.getOriginalFilename() != null ? fichier.getOriginalFilename() : nom);
            description.put("type", fichier.getContentType());
            description.put("taille", fichier.getSize());
            resultat.put(champ, description);
        });
        apresValidation(() -> jeter(remplaces));
        siAnnulation(() -> jeter(deposesIci));
        return resultat;
    }

    private Map<String, MultipartFile> relireFichiers(WorkflowOperationEnAttenteEntity op) {
        Map<String, MultipartFile> resultat = new LinkedHashMap<>();
        if (op.getFichiers() == null) {
            return resultat;
        }
        op.getFichiers().forEach((champ, d) -> {
            String objet = Objects.toString(d.get("objet"), null);
            if (objet == null) {
                return;
            }
            try (InputStream in = minioService.downloadFile(objet)) {
                resultat.put(champ, new FichierEnMemoire(champ, Objects.toString(d.get("nom"), champ),
                        Objects.toString(d.get("type"), "application/octet-stream"), in.readAllBytes()));
            } catch (Exception e) {
                throw new ConflitMetierException("FICHIER_INDISPONIBLE",
                        "Le fichier « " + d.get("nom") + " » n'est plus disponible : redéposez-le.");
            }
        });
        return resultat;
    }

    private static List<String> objetsDe(WorkflowOperationEnAttenteEntity op) {
        if (op.getFichiers() == null) {
            return List.of();
        }
        return op.getFichiers().values().stream()
                .map(d -> Objects.toString(d.get("objet"), null))
                .filter(Objects::nonNull)
                .toList();
    }

    private void jeter(List<String> objets) {
        for (String objet : objets) {
            try {
                minioService.deleteFile(objet);
            } catch (Exception e) {
                log.warn("Fichier en attente non supprimé : {}", objet);
            }
        }
    }

    private static String nomSur(String original) {
        String nom = original != null ? original.replace("\\", "/") : "fichier";
        nom = nom.substring(nom.lastIndexOf('/') + 1).replaceAll("[^a-zA-Z0-9._-]", "_");
        return nom.isBlank() ? "fichier" : nom;
    }

    // ─── Divers ──────────────────────────────────────────────────────────────

    private Optional<WorkflowOperationEnAttenteEntity> creationDeLEtape(UUID instanceId, UUID etapeId) {
        return enAttente(instanceId).stream()
                .filter(o -> o.getNature() == Nature.CREATION)
                .filter(o -> o.getEtapeDefinition() != null && o.getEtapeDefinition().getId().equals(etapeId))
                .findFirst();
    }

    private String echec(WorkflowOperationEnAttenteEntity op) {
        String quoi = op.getNature() == Nature.CREATION
                ? "La création de « " + catalogue.libelle(op.getTypeEntite()) + " »"
                : "La modification de « " + catalogue.libelle(op.getTypeEntite()) + " »";
        String ou = op.getEtapeDefinition() != null ? " (étape « " + op.getEtapeDefinition().getIntitule() + " »)" : "";
        return quoi + ou + " est impossible, rien n'a été écrit : ";
    }

    private static String messageLisible(Throwable e) {
        Throwable cause = e;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        String message = cause.getMessage() != null ? cause.getMessage() : cause.getClass().getSimpleName();
        return message.length() > 300 ? message.substring(0, 300) + "…" : message;
    }

    private static UUID uuid(String valeur) {
        try {
            return UUID.fromString(valeur);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Après la validation de la transaction en cours, ou tout de suite s'il n'y en a pas. */
    private static void apresValidation(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    /** Si la transaction en cours est annulée ; sans transaction, rien à rattraper. */
    private static void siAnnulation(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status == STATUS_ROLLED_BACK) {
                        action.run();
                    }
                }
            });
        }
    }

    /** L'initiateur et chaque valideur qui a saisi une entité apprennent ce qui a été créé. */
    private void notifier(WorkflowInstanceEntity instance, List<WorkflowOperationEnAttenteEntity> creees) {
        if (creees.isEmpty()) {
            return;
        }
        String liste = creees.stream()
                .map(op -> catalogue.libelle(op.getTypeEntite()) + " (" + op.getEntiteId() + ")")
                .collect(Collectors.joining(", "));
        String circuit = instance.getWorkflowDefinition() != null ? instance.getWorkflowDefinition().getIntitule() : "";
        Set<UUID> destinataires = new LinkedHashSet<>();
        if (instance.getInitiateur() != null) {
            destinataires.add(instance.getInitiateur().getId());
        }
        creees.stream().map(WorkflowOperationEnAttenteEntity::getSaisiParId).filter(Objects::nonNull)
                .forEach(destinataires::add);
        Set<SendNotificationInput> messages = new LinkedHashSet<>();
        for (UUID id : destinataires) {
            Optional<UtilisateurEntity> compte = userRepository.findById(id);
            if (compte.isEmpty()) {
                continue;
            }
            UtilisateurEntity u = compte.get();
            messages.add(new SendNotificationInput(
                    "Entités créées par le circuit " + circuit,
                    "Le circuit « " + circuit + " » est approuvé. Ont été créés : " + liste + ".",
                    null, u.getEmail(), u.getPrenom() + " " + u.getNom(), u.getId(), CanalNotification.IN_APP,
                    instance.getId(), null));
        }
        try {
            if (!messages.isEmpty()) {
                notificationService.sendNotificationList(messages);
            }
        } catch (RuntimeException e) {
            log.warn("Circuit {} : notification des créations non envoyée", instance.getId(), e);
        }
    }
}
