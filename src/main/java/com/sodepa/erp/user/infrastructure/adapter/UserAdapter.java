package com.sodepa.erp.user.infrastructure.adapter;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.SignalementDoublon;
import com.sodepa.erp.share.doublons.VerificationCreation;
import com.sodepa.erp.user.application.IdentifiantsDeConnexion;
import com.sodepa.erp.user.infrastructure.adapter.regles.RegleCreationUser;
import com.sodepa.erp.workflow.application.creation.ControleCreation;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.workflow.application.WorkflowService;
import com.sodepa.erp.workflow.application.WorkflowStateService;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowInstanceEntity;
import com.sodepa.erp.workflow.presentation.responses.WorkflowCurrentDataResponse;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.comptabilite.generale.application.inputs.ValidateOrRejectSubmissionInput;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.user.UserAdapterInterface;
import com.sodepa.erp.share.*;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.user.application.outputs.HabilitationOutput;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.application.inputs.*;
import com.sodepa.erp.user.application.outputs.AnnuaireUtilisateurOutput;
import com.sodepa.erp.user.application.outputs.UserOutput;
import com.sodepa.erp.user.application.outputs.UserRecordSmartOutput;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.event.UserEventInput;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.sodepa.erp.authentication.application.ports.KeycloakProvisioningPort;
import com.sodepa.erp.authentication.application.ports.MotDePasseInitial;
import com.sodepa.erp.authentication.infrastructure.adapter.MotsDePasseProvisoires;

import java.text.Normalizer;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Adaptateur pour la gestion des utilisateurs, implémentant l'interface commune de récupération d'utilisateur.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class UserAdapter implements UserAdapterInterface {

    private static final java.util.List<String> USER_WORKFLOW_ENTITY_NAMES = java.util.List.of("USER", "UtilisateurEntity");

    private final UserRepository userRepository;
    private final WorkflowService workflowService;
    private final WorkflowStateService workflowStateService;
    private final FileStorageService fileStorageService;
    private final ObjectMapper objectMapper;
    private final UtilsService utilsService;
    private final KeycloakProvisioningPort keycloakProvisioningPort;
    private final UserManagementEnginePort userManagementEnginePort;
    private final Clock clock;
    private final MotsDePasseProvisoires motsDePasseProvisoires;
    private final ControleCreation controleCreation;
    private final RegleCreationUser regle;

    private static final int MAX_PAGE_SIZE = 100;
    private static final String PROFILE_PICTURES_PATH = "/user/profile_pictures";
    /** Début de la clé MinIO d'une photo de profil, dans son URL. */
    private static final String CLE_PHOTO = "user/profile_pictures/";

    /**
     * Lettres accentuées que l'annuaire ignore, et leur équivalent, position
     * par position (contrat de {@code translate}). Les majuscules sont
     * ramenées en minuscules avant : seules les minuscules figurent ici.
     */
    private static final String ACCENTS = "àáâãäåçèéêëìíîïñòóôõöùúûüýÿ";
    private static final String SANS_ACCENTS = "aaaaaaceeeeiiiinooooouuuuyy";
    private static final Sort TRI_ANNUAIRE = Sort.by("nom", "prenom");

    @Override
    @Transactional(readOnly = true)
    public UserRecordSmartOutput getUserById(UUID id) {
        if (id == null) return null;
        return userRepository.findById(id).map(user -> UserRecordSmartOutput.builder()
                .id(user.getId())
                .name(user.getNom() + " " + user.getPrenom())
                .image(user.getPhotoProfile())
                .status(user.isActif())
                .build()).orElse(null);
    }

    @Transactional
    public UserOutput getUserOutputById(UUID id) {
        // Une seule permission, quelle que soit la fiche : sa propre fiche se
        // lit par /profile, ouverte à tous. La lecture des fiches complètes
        // (e-mail, téléphones, habilitations) ne s'ouvre plus avec la création,
        // la modification ou la validation d'un compte : ceux qui les tiennent
        // reçoivent aussi GET_FULL_USER_INFO.
        utilsService.hasPermission(Permissions.GET_FULL_USER_INFO);
        java.util.Optional<UtilisateurEntity> opt = userRepository.findById(id);
        java.util.Optional<WorkflowInstanceEntity> activeWfOpt = workflowStateService.findActiveInstanceForEntity(USER_WORKFLOW_ENTITY_NAMES, id);

        if (opt.isPresent()) {
            UtilisateurEntity entity = opt.get();
            if (activeWfOpt.isPresent()) {
                return buildUserOutputFromWorkflow(id, entity, activeWfOpt.get());
            }
            return toOutput(entity);
        }

        if (activeWfOpt.isPresent()) {
            return buildUserOutputFromWorkflow(id, null, activeWfOpt.get());
        }

        throw new IllegalArgumentException("Utilisateur introuvable avec l'ID: " + id);
    }

    @Transactional(readOnly = true)
    public UserOutput getUserOutPutProfile() {
        UserData userData = utilsService.getCurrentUserData();
        return userRepository.findById(UUID.fromString(userData.userId())).map(this::toOutput)
                .orElseThrow(() -> new IllegalArgumentException("Utilisateur introuvable."));
    }

    /**
     * Page des comptes, filtrée par nature si demandé. Les créations en attente
     * de validation (toujours des comptes hors employé) s'ajoutent à la première
     * page, sauf quand on ne demande que les comptes d'employé.
     */
    @Transactional
    public PageRecord<UserOutput> getPage(Pageable pageable, NatureCompte nature) {
        utilsService.hasPermission(Permissions.GET_FULL_USER_INFO);
        if (pageable.getPageSize() > MAX_PAGE_SIZE) {
            pageable = PageRequest.of(pageable.getPageNumber(), MAX_PAGE_SIZE, pageable.getSort());
        }
        Page<UtilisateurEntity> page = nature == null
                ? userRepository.findAll(pageable)
                : userRepository.findByNatureCompte(nature, pageable);
        Map<UUID, WorkflowInstanceEntity> activeById = workflowStateService.findActiveInstancesByEntityUuid(USER_WORKFLOW_ENTITY_NAMES);
        java.util.Set<UUID> materializedIds = new java.util.HashSet<>();
        java.util.List<UserOutput> items = new java.util.ArrayList<>();

        for (UtilisateurEntity entity : page.getContent()) {
            materializedIds.add(entity.getId());
            WorkflowInstanceEntity wf = activeById.get(entity.getId());
            if (wf != null) {
                items.add(buildUserOutputFromWorkflow(entity.getId(), entity, wf));
            } else {
                items.add(this.toOutput(entity));
            }
        }

        if (pageable.getPageNumber() == 0 && nature != NatureCompte.EMPLOYE) {
            for (Map.Entry<UUID, WorkflowInstanceEntity> entry : activeById.entrySet()) {
                if (materializedIds.contains(entry.getKey()) || userRepository.existsById(entry.getKey())) {
                    continue;
                }
                items.add(buildUserOutputFromWorkflow(entry.getKey(), null, entry.getValue()));
            }
        }

        boolean paged = page.getPageable().isPaged();
        return new PageRecord<>(
                items,
                items.isEmpty(),
                page.isFirst(),
                page.isLast(),
                page.getNumber(),
                items.size(),
                PageableRecord.builder()
                        .offset(paged ? page.getPageable().getOffset() : 0L)
                        .pageNumber(paged ? (long) page.getPageable().getPageNumber() : 0L)
                        .pageSize(paged ? (long) page.getPageable().getPageSize() : 0L)
                        .paged(paged)
                        .sort(page.getPageable().getSort())
                        .unpaged(!paged)
                        .build(),
                page.getSize(),
                page.getSort(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }

    private UserOutput buildUserOutputFromWorkflow(UUID id, UtilisateurEntity base, WorkflowInstanceEntity wf) {
        WorkflowCurrentDataResponse current = workflowStateService.getCachedCurrentData(wf);
        Map<String, Object> data = current.getData() != null ? current.getData() : Map.of();
        java.util.List<String> attachments = current.getAttachments() == null ? java.util.List.of()
                : current.getAttachments().stream().map(m -> m.get("url") != null ? m.get("url").toString() : m.toString()).toList();
        UserEventInput evt = null;
        try {
            evt = objectMapper.convertValue(data, UserEventInput.class);
        } catch (Exception ignored) {}

        return new UserOutput(
                id,
                evt != null && evt.username() != null ? evt.username() : (base != null ? base.getUsername() : ""),
                evt != null && evt.nom() != null ? evt.nom() : (base != null ? base.getNom() : ""),
                evt != null && evt.prenom() != null ? evt.prenom() : (base != null ? base.getPrenom() : ""),
                evt != null && evt.email() != null ? evt.email() : (base != null ? base.getEmail() : ""),
                evt != null && evt.photoProfile() != null ? evt.photoProfile() : (base != null ? base.getPhotoProfile() : ""),
                evt != null ? evt.actif() : (base == null || base.isActif()),
                evt != null && evt.telephones() != null ? evt.telephones() : (base != null ? base.getTelephones() : java.util.Set.of()),
                base != null ? userManagementEnginePort.resolveEffectivePermissions(base.getId()) : java.util.Set.of(),
                base != null ? base.getNatureCompte() : NatureCompte.HORS_EMPLOYE,
                evt != null ? evt.finAcces() : (base != null ? base.getFinAcces() : null),
                true,
                true,
                wf.getId(),
                wf.getStatut() != null ? wf.getStatut().name() : null,
                current.getOperationType() != null ? current.getOperationType() : (base != null ? "UPDATE" : "CREATE"),
                attachments
        );
    }

    /**
     * Annuaire léger des comptes actifs, pour désigner une personne.
     *
     * <p>
     * Ouvert à tout compte connecté : il ne rend que l'identifiant et le nom,
     * ce que tout écran qui désigne un responsable doit pouvoir afficher. La
     * saisie est cherchée dans les deux ordres du nom, sans casse ni accent,
     * et dans l'identifiant de connexion ; le tri par nom est imposé pour que
     * l'autocomplétion reste stable d'une frappe à l'autre.
     * </p>
     */
    @Transactional(readOnly = true)
    public PageRecord<AnnuaireUtilisateurOutput> rechercherAnnuaire(RechercheAnnuaireInput input) {
        Pageable demandee = input.pageable();
        Pageable pageable = PageRequest.of(demandee.getPageNumber(),
                Math.min(demandee.getPageSize(), MAX_PAGE_SIZE), TRI_ANNUAIRE);
        Page<AnnuaireUtilisateurOutput> page = userRepository
                .rechercherAnnuaire(motifAnnuaire(input.q()), ACCENTS, SANS_ACCENTS, pageable)
                .map(u -> new AnnuaireUtilisateurOutput(u.getId(),
                        (u.getPrenom() + " " + u.getNom()).strip(), u.isActif()));
        return versPageRecord(page);
    }

    /**
     * Motif {@code LIKE} de l'annuaire : minuscules, sans accent, espaces
     * réduits à un seul, comme la concaténation « prénom nom » côté base.
     * Les jokers {@code %} et {@code _} tapés par l'utilisateur sont retirés :
     * ils élargiraient la recherche à son insu.
     */
    private static String motifAnnuaire(String q) {
        if (q == null || q.isBlank()) {
            return "%";
        }
        String normalise = Normalizer.normalize(q, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[%_]", "")
                .replaceAll("\\s+", " ")
                .strip();
        return "%" + normalise + "%";
    }

    private static <T> PageRecord<T> versPageRecord(Page<T> page) {
        boolean paged = page.getPageable().isPaged();
        return new PageRecord<>(
                page.getContent(),
                page.isEmpty(),
                page.isFirst(),
                page.isLast(),
                page.getNumber(),
                page.getNumberOfElements(),
                PageableRecord.builder()
                        .offset(paged ? page.getPageable().getOffset() : 0L)
                        .pageNumber(paged ? (long) page.getPageable().getPageNumber() : 0L)
                        .pageSize(paged ? (long) page.getPageable().getPageSize() : 0L)
                        .paged(paged)
                        .sort(page.getPageable().getSort())
                        .unpaged(!paged)
                        .build(),
                page.getSize(),
                page.getSort(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }

    @Transactional(readOnly = true)
    public PageRecord<UserOutput> search(SearchUsersInput input) {
        utilsService.hasPermission(Permissions.GET_FULL_USER_INFO);
        Pageable pageable = input.pageable();
        if (pageable.getPageSize() > MAX_PAGE_SIZE) {
            pageable = PageRequest.of(pageable.getPageNumber(), MAX_PAGE_SIZE, pageable.getSort());
        }
        Page<UtilisateurEntity> page = userRepository.searchUsers(
                input.nom(), input.prenom(), input.email(), input.telephone(), input.nature(), pageable
        );
        return versPageRecord(page.map(this::toOutput));
    }

    @Transactional
    public SubmissionOutput initCreateUser(CreateUserInput input) {
        utilsService.hasPermission(Permissions.INIT_CREATE_USER);
        SignalementDoublon doublon = controleCreation.exiger(regle, input, null);

        // Contrôles passés : la photo n'est déposée que pour une demande recevable.
        String photoUrl = stockerPhoto(input.photoProfile());

        UUID newUserId = UUID.randomUUID();
        String currentUserId = utilsService.getCurrentUser().getUserData().get().userId();

        // L'identifiant de connexion est attribué à la création réelle.
        UserEventInput event = new UserEventInput(
                newUserId,
                null,
                input.nom(),
                input.prenom(),
                input.email(),
                photoUrl,
                input.telephones(),
                input.finAcces(),
                true,
                currentUserId
        );

        Map<String, Object> payload = objectMapper.convertValue(event, Map.class);
        UUID requestId = workflowService.submitChange(
                MakerCheckerEntityName.USER,
                newUserId.toString(),
                payload,
                MakerCheckerOperationType.CREATE,
                null,
                doublon
        );

        // Les deux identifiants dont le client a besoin ensuite : `requestId`
        // pour appeler `validate_or_reject`, `newUserId` pour retrouver le
        // compte une fois la demande acceptée.
        return new SubmissionOutput(requestId, newUserId);
    }

    /** Contrôle une création de compte sans rien écrire : fin d'accès, compte de même e-mail. */
    @Transactional(readOnly = true)
    public VerificationCreation verifierCreation(CreateUserInput input) {
        utilsService.hasPermission(Permissions.INIT_CREATE_USER);
        return controleCreation.verifier(regle, input);
    }

    /**
     * Règles d'une création de compte, sous leur champ : fin d'accès renseignée
     * et future. L'e-mail relève de la clé de {@link RegleCreationUser} ;
     * l'identifiant n'est plus saisi. N'écrit rien.
     */
    @Transactional(readOnly = true)
    public void controlerCreation(CreateUserInput input, Constats constats) {
        constats.verifier("finAcces", () -> exigerFinAccesFuture(input.finAcces()));
    }

    /**
     * Crée un compte hors employé au terme d'un circuit de validation, qui
     * tient lieu de demande maker-checker : mêmes règles qu'à la soumission,
     * même création qu'à l'acceptation (Keycloak, mot de passe provisoire).
     *
     * @param makerId compte qui a saisi la création
     * @return identifiant du compte créé
     */
    @Transactional
    public UUID creerDepuisCircuit(CreateUserInput input, UUID makerId) {
        UUID id = UUID.randomUUID();
        creation(new UserEventInput(id, null, input.nom(), input.prenom(), input.email(), null,
                input.telephones(), input.finAcces(), true, makerId != null ? makerId.toString() : null), id);
        return id;
    }

    /**
     * Demandes de création ou de modification d'utilisateur en attente d'un
     * checker.
     *
     * <p>
     * Réservé à qui peut trancher : lister ce qu'on n'a pas le droit de valider
     * exposerait des données de comptes sans contrepartie.
     * </p>
     */
    @Transactional(readOnly = true)
    public PageRecord<MakerCheckerSmartOutput> findPendingRequests(Pageable pageable) {
        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_USER);

        // Ses propres soumissions sont écartées : le maker-checker interdit de
        // valider ce qu'on a soumis soi-même, et `validateOrReject` le refuse
        // par un 400. Les afficher ici revenait à proposer une action qui ne
        // pouvait qu'échouer.
        String moi = utilsService.getCurrentUser().getUserData().get().userId();
        return workflowService.findAllToValideByOther(
                pageable, MakerCheckerEntityName.USER, MakerCheckerStatus.PENDING, moi);
    }

    @Transactional
    public void initUpdateUser(UpdateUserInput input) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_USER);

        UtilisateurEntity user = userRepository.findById(input.id())
                .orElseThrow(() -> new IllegalArgumentException("Utilisateur introuvable avec l'ID: " + input.id()));
        exigerFinAccesConforme(user, input.finAcces(), input.actif());

        String currentUserId = utilsService.getCurrentUser().getUserData().get().userId();

        // Photo absente : la demande ne la change pas (seul initChangePhoto en apporte une).
        UserEventInput event = new UserEventInput(
                user.getId(),
                user.getUsername(),
                input.nom(),
                input.prenom(),
                input.email(),
                null,
                input.telephones(),
                input.finAcces(),
                input.actif(),
                currentUserId
        );

        Map<String, Object> payload = objectMapper.convertValue(event, Map.class);
        workflowService.submitChange(
                MakerCheckerEntityName.USER,
                user.getId().toString(),
                payload,
                MakerCheckerOperationType.UPDATE
        );
    }

    @Transactional
    public void initChangePhoto(ChangePhotoInput input) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_USER);

        UtilisateurEntity user = userRepository.findById(input.id())
                .orElseThrow(() -> new IllegalArgumentException("Utilisateur introuvable avec l'ID: " + input.id()));

        String photoUrl = stockerPhoto(input.photoProfile());

        String currentUserId = utilsService.getCurrentUser().getUserData().get().userId();

        UserEventInput event = new UserEventInput(
                user.getId(),
                user.getUsername(),
                user.getNom(),
                user.getPrenom(),
                user.getEmail(),
                photoUrl,
                user.getTelephones(),
                user.getFinAcces(),
                user.isActif(),
                currentUserId
        );

        Map<String, Object> payload = objectMapper.convertValue(event, Map.class);
        workflowService.submitChange(
                MakerCheckerEntityName.USER,
                user.getId().toString(),
                payload,
                MakerCheckerOperationType.UPDATE
        );
    }

    @Transactional
    public void changePhoto(ChangePhotoInput input) {
        UserData userData = utilsService.getCurrentUserData();

        UtilisateurEntity user = userRepository.findById(UUID.fromString(userData.userId()))
                .orElseThrow(() -> new IllegalArgumentException("Utilisateur introuvable avec l'ID: " + userData.userId()));

        String photoUrl = stockerPhoto(input.photoProfile());
        String ancienne = user.getPhotoProfile();

        // Sa propre photo ne passe pas par un circuit : changement personnel, sans effet sur les droits.
        user.setPhotoProfile(photoUrl);
        userRepository.save(user);
        if (ancienne != null && !ancienne.equals(photoUrl)) {
            supprimerPhotoApresValidation(ancienne);
        }


        log.info("Photo de profil mise à jour pour l'utilisateur {} ({})", user.getUsername(), user.getId());
    }

    @Transactional
    public void validateOrReject(ValidateOrRejectSubmissionInput input) {
        // Avant toute lecture : sans la permission, l'existence de la demande ne se révèle pas.
        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_USER);
        MakerCheckerOutput checkerOutput = workflowService.findById(input.id(), MakerCheckerEntityName.USER);
        MakerCheckerStatus currentStatus = checkerOutput.status();
        if (currentStatus != MakerCheckerStatus.PENDING) {
            throw new IllegalArgumentException(String.format(
                    "Transition invalide: impossible de passer de %s à %s.", currentStatus, input.decision()));
        }

        UUID checkerId = UUID.fromString(utilsService.getCurrentUser().getUserData().get().userId());

        if (checkerOutput.maker().id().equals(checkerId)) {
            // 409 : la demande est valide, c'est l'état du système qui s'y
            // oppose. Un 400 laissait croire à un corps mal formé, que le
            // client aurait tenté de corriger sans jamais y parvenir.
            throw new ConflitMetierException(
                    "Vous ne pouvez pas valider une demande que vous avez soumise.");
        }

        try {
            validation(checkerOutput);
        } catch (ConflitMetierException e) {
            // Expirée : son statut est déjà enregistré à part, la photo proposée ne servira plus.
            if ("DEMANDE_EXPIREE".equals(e.getCode())) {
                supprimerPhoto(photoProposee(checkerOutput));
            }
            throw e;
        }

        if (MakerCheckerStatus.REJECTED.equals(input.decision())) {
            workflowService.update(checkerOutput.id(), MakerCheckerStatus.REJECTED, input.notes(), checkerId.toString());
            supprimerPhotoApresValidation(photoProposee(checkerOutput));
        } else if (MakerCheckerStatus.ACCEPTED.equals(input.decision())) {
            UUID entityId = UUID.fromString(checkerOutput.entityPk());
            UserEventInput event = objectMapper.convertValue(checkerOutput.payload(), UserEventInput.class);
            if (checkerOutput.checkerOperationType() == MakerCheckerOperationType.CREATE) {
                creation(event, entityId);
            } else if (checkerOutput.checkerOperationType() == MakerCheckerOperationType.UPDATE) {
                String ancienne = photoRemplacee(event);
                update(event);
                supprimerPhotoApresValidation(ancienne);
            }
            workflowService.update(checkerOutput.id(), MakerCheckerStatus.ACCEPTED, input.notes(), checkerId.toString());
        }
    }

    private void validation(MakerCheckerOutput request) {
        workflowService.validate(request.id(), request.createdAt(), request.expiredAt());
        UtilisateurEntity entity = userRepository.findById(UUID.fromString(request.entityPk())).orElse(null);
        if (request.checkerOperationType() == MakerCheckerOperationType.CREATE && Objects.nonNull(entity)) {
            throw new IllegalArgumentException("L'utilisateur existe déjà.");
        } else if (request.checkerOperationType() == MakerCheckerOperationType.UPDATE && Objects.isNull(entity)) {
            throw new IllegalArgumentException("L'utilisateur n'existe pas.");
        }
    }

    /**
     * Crée le compte validé : toujours hors employé (RG-HAB-003), sans droit
     * avant qu'un profil lui soit attribué. Valider une création ne déclenche
     * plus rien d'autre : la fin du démarrage est une action explicite
     * ({@link FinInitialisationAdapter}).
     */
    private void creation(UserEventInput demande, UUID id) {
        // Règles rejouées : la date a pu passer, l'e-mail être pris pendant que la demande attendait.
        controleCreation.exigerALaCreation(regle, new CreateUserInput(demande.nom(), demande.prenom(),
                demande.email(), demande.telephones(), demande.finAcces(), null));
        UserEventInput payload = avecIdentifiant(demande);
        // Le compte Keycloak est créé AVANT l'enregistrement en base : c'est lui
        // qui fournit l'identifiant `iam`, colonne NOT NULL de `utilisateurs`.
        // L'ordre inverse faisait échouer toute validation de création sur une
        // violation de contrainte. Même séquence que `UserSeeder`.
        // Mot de passe provisoire propre au compte (#219), envoyé au titulaire
        // une fois la validation enregistrée.
        MotDePasseInitial motDePasse = motsDePasseProvisoires.nouveau();
        UUID iam = keycloakProvisioningPort.createKeycloakUser(
                id,
                payload.username(),
                payload.email(),
                payload.prenom(),
                payload.nom(),
                payload.actif(),
                motDePasse
        );

        UtilisateurEntity entity = UtilisateurEntity.builder()
                .id(id)
                .iam(iam)
                .username(payload.username())
                .nom(payload.nom())
                .prenom(payload.prenom())
                .email(payload.email())
                .photoProfile(payload.photoProfile())
                .telephones(payload.telephones())
                .natureCompte(NatureCompte.HORS_EMPLOYE)
                .finAcces(payload.finAcces())
                .actif(payload.actif())
                .build();
        userRepository.save(entity);
        motsDePasseProvisoires.envoyer(payload.email(), payload.prenom() + " " + payload.nom(),
                payload.username(), motDePasse.valeur());
        log.info("Création approuvée du compte hors employé {} (fin d'accès {}).", id, payload.finAcces());
    }

    /**
     * L'identifiant de connexion du compte créé : celui d'une demande soumise
     * avant son attribution à la création, s'il est encore libre, sinon
     * {@code prénom.nom} suivi d'un numéro s'il est pris.
     */
    private UserEventInput avecIdentifiant(UserEventInput demande) {
        String saisi = demande.username() != null ? demande.username().trim() : "";
        String identifiant = !saisi.isEmpty() && !userRepository.existsByUsernameIgnoreCase(saisi)
                ? saisi
                : IdentifiantsDeConnexion.attribuer(demande.prenom(), demande.nom(), userRepository::existsByUsernameIgnoreCase);
        return new UserEventInput(demande.id(), identifiant, demande.nom(), demande.prenom(), demande.email(),
                demande.photoProfile(), demande.telephones(), demande.finAcces(), demande.actif(), demande.userId());
    }

    /**
     * Dépose une photo de profil dans MinIO, et l'en retire si la transaction
     * est annulée : sinon le fichier restait sans aucun compte pour le porter.
     *
     * @return URL de la photo, ou {@code null} sans fichier
     */
    private String stockerPhoto(MultipartFile photo) {
        if (photo == null || photo.isEmpty()) {
            return null;
        }
        String url = fileStorageService.storeFileImage(photo, PROFILE_PICTURES_PATH);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int statut) {
                    if (statut == STATUS_ROLLED_BACK) {
                        supprimerPhoto(url);
                    }
                }
            });
        }
        return url;
    }

    /**
     * Photo apportée par la demande : celle d'une création, ou celle d'une
     * modification quand elle diffère de la photo actuelle du compte.
     */
    private String photoProposee(MakerCheckerOutput demande) {
        Object photo = demande.payload() != null ? demande.payload().get("photoProfile") : null;
        if (photo == null || photo.toString().isBlank()) {
            return null;
        }
        if (demande.checkerOperationType() == MakerCheckerOperationType.CREATE) {
            return photo.toString();
        }
        if (demande.checkerOperationType() != MakerCheckerOperationType.UPDATE) {
            return null;
        }
        String actuelle = userRepository.findById(UUID.fromString(demande.entityPk()))
                .map(UtilisateurEntity::getPhotoProfile).orElse(null);
        return photo.toString().equals(actuelle) ? null : photo.toString();
    }

    /** Photo actuelle que la modification remplace, ou {@code null} si elle n'en apporte pas d'autre. */
    private String photoRemplacee(UserEventInput event) {
        if (event.photoProfile() == null || event.photoProfile().isBlank()) {
            return null;
        }
        String actuelle = userRepository.findById(event.id()).map(UtilisateurEntity::getPhotoProfile).orElse(null);
        return actuelle != null && !actuelle.isBlank() && !actuelle.equals(event.photoProfile()) ? actuelle : null;
    }

    /** Supprime la photo une fois la décision validée : annulée, la décision la laisse en place. */
    private void supprimerPhotoApresValidation(String url) {
        if (url == null || url.isBlank()) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    supprimerPhoto(url);
                }
            });
        } else {
            supprimerPhoto(url);
        }
    }

    /**
     * Retire une photo de profil de MinIO. Un échec se journalise sans remonter :
     * l'opération métier est déjà jouée, un fichier en trop ne doit pas l'annuler.
     */
    void supprimerPhoto(String url) {
        if (url == null) {
            return;
        }
        int debut = url.indexOf(CLE_PHOTO);
        if (debut < 0) {
            return;
        }
        String cle = url.substring(debut);
        try {
            fileStorageService.deleteFile(cle);
        } catch (RuntimeException e) {
            log.warn("Photo de profil {} non supprimée de MinIO : {}", cle, e.getMessage());
        }
    }

    private void update(UserEventInput payload) {
        UtilisateurEntity entity = userRepository.findById(payload.id())
                .orElseThrow(() -> new IllegalArgumentException("Utilisateur introuvable avec l'ID: " + payload.id()));

        entity.setNom(payload.nom());
        entity.setPrenom(payload.prenom());
        entity.setEmail(payload.email());
        if (payload.photoProfile() != null) {
            entity.setPhotoProfile(payload.photoProfile());
        }
        entity.setTelephones(payload.telephones());
        exigerFinAccesConforme(entity, payload.finAcces(), payload.actif());
        entity.setFinAcces(payload.finAcces());
        entity.setActif(payload.actif());
        userManagementEnginePort.evictAuthCache(entity.getId());

        userRepository.save(entity);
        log.info("Mise à jour approuvée de l'utilisateur. PK: {}", payload.id());
    }

    private UserOutput toOutput(UtilisateurEntity entity) {
        return new UserOutput(
                entity.getId(),
                entity.getUsername(),
                entity.getNom(),
                entity.getPrenom(),
                entity.getEmail(),
                fileStorageService.getPresignedUrlFromFullUrl(entity.getPhotoProfile(), 1),
                entity.isActif(),
                entity.getTelephones(),
                userManagementEnginePort.resolveEffectivePermissions(entity.getId()),
                entity.getNatureCompte(),
                entity.getFinAcces()
        );
    }

    /**
     * Habilitations effectives d'un compte, chacune avec ce qui la lui donne.
     * Même permission que la fiche complète : elles en font partie.
     */
    @Transactional(readOnly = true)
    public java.util.List<HabilitationOutput> habilitations(UUID id) {
        utilsService.hasPermission(Permissions.GET_FULL_USER_INFO);
        if (!userRepository.existsById(id)) {
            throw new RessourceIntrouvableException("Compte introuvable : " + id + ".");
        }
        return userManagementEnginePort.resolveHabilitations(id);
    }

    /** Une fin d'accès postérieure à aujourd'hui (RG-HAB-010). */
    private void exigerFinAccesFuture(LocalDate finAcces) {
        if (finAcces == null) {
            throw new RequeteInvalideException("FIN_ACCES_OBLIGATOIRE",
                    "Un compte hors employé a une fin d'accès : renseignez-la.");
        }
        if (!finAcces.isAfter(LocalDate.now(clock))) {
            throw new RequeteInvalideException("FIN_ACCES_PASSEE",
                    "La fin d'accès doit être postérieure à aujourd'hui.");
        }
    }

    /**
     * Fin d'accès d'une modification : aucune pour le compte d'un employé, dont
     * l'accès suit le contrat ; obligatoire pour un compte hors employé, racines
     * exceptées, et future si le compte reste ou redevient actif. Un compte dont
     * la fin d'accès est passée ne se réactive qu'en la prolongeant.
     */
    private void exigerFinAccesConforme(UtilisateurEntity compte, LocalDate finAcces, boolean actif) {
        if (compte.estCompteEmploye()) {
            if (finAcces != null) {
                throw new RequeteInvalideException("FIN_ACCES_EMPLOYE",
                        "Le compte d'un employé n'a pas de fin d'accès : son accès suit son contrat.");
            }
            return;
        }
        if (compte.estCompteRacine() && finAcces == null) {
            return;
        }
        if (finAcces == null) {
            throw new RequeteInvalideException("FIN_ACCES_OBLIGATOIRE",
                    "Un compte hors employé a une fin d'accès : renseignez-la.");
        }
        if (actif && finAcces.isBefore(LocalDate.now(clock))) {
            throw new RequeteInvalideException("FIN_ACCES_PASSEE",
                    "La fin d'accès est passée : prolongez-la pour garder le compte actif.");
        }
    }
}
