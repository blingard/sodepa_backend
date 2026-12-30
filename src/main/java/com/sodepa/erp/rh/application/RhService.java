package com.sodepa.erp.rh.application;

import com.sodepa.erp.rh.infrastructure.adapter.regles.RegleCreationDerogation;
import com.sodepa.erp.rh.infrastructure.adapter.regles.RegleCreationEmploye;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.SignalementDoublon;
import com.sodepa.erp.share.doublons.VerificationCreation;
import com.sodepa.erp.workflow.application.creation.ControleCreation;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.audit.application.inputs.MakerCheckerMessageInput;
import com.sodepa.erp.audit.application.usecase.AuditEventPublisher;
import com.sodepa.erp.comptabilite.generale.application.inputs.ValidateOrRejectSubmissionInput;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.workflow.application.WorkflowService;
import com.sodepa.erp.workflow.application.WorkflowStateService;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowInstanceEntity;
import com.sodepa.erp.workflow.presentation.responses.WorkflowCurrentDataResponse;
import com.sodepa.erp.organigramme.infrastructure.entities.DerogationPermissionEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutDerogation;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.DerogationPermissionRepository;
import com.sodepa.erp.organigramme.infrastructure.adapter.PostesOccupes;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import com.sodepa.erp.organigramme.presentation.requests.AccorderDerogationRequest;
import com.sodepa.erp.organigramme.presentation.responses.DerogationPermissionResponse;
import com.sodepa.erp.rh.infrastructure.entities.*;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.rh.infrastructure.repo.GrilleSalarialeRepository;
import com.sodepa.erp.rh.presentation.requests.CreerEmployeRequest;
import com.sodepa.erp.rh.presentation.requests.ModifierEmployeRequest;
import com.sodepa.erp.rh.presentation.responses.EmployeChoixResponse;
import com.sodepa.erp.rh.presentation.responses.EmployeResponse;
import com.sodepa.erp.rh.presentation.responses.GrilleSalarialeResponse;
import com.sodepa.erp.rh.infrastructure.repo.ContratTravailRepository;
import com.sodepa.erp.rh.presentation.requests.ApprobationContratDgRequest;
import com.sodepa.erp.rh.presentation.responses.ContratTravailResponse;
import com.sodepa.erp.workflow.application.WorkflowService;
import com.sodepa.erp.workflow.presentation.requests.DemarrerWorkflowRequest;
import com.sodepa.erp.share.CodeSequenceService;
import com.sodepa.erp.share.MakerCheckerOutput;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Service métier d'application implémentant la logique et les règles de gestion pour `RhService` au sein de la SODEPA.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RhService {

    private final EmployeRepository employeRepository;
    private final GrilleSalarialeRepository grilleSalarialeRepository;
    private final UniteOrganisationnelleRepository uniteRepository;
    private final PostesOccupes postesOccupes;
    private final UserRepository userRepository;
    private final DerogationPermissionRepository derogationPermissionRepository;
    private final AuditEventPublisher auditEventPublisher;
    private final UtilsService utilsService;
    private final ObjectMapper objectMapper;
        private final ContratTravailRepository contratTravailRepository;
    private final WorkflowService workflowService;
    private final WorkflowStateService workflowStateService;
    private final ControleCreation controleCreation;
    private final RegleCreationEmploye regleEmploye;
    private final RegleCreationDerogation regleDerogation;

    private static final List<String> EMPLOYE_WORKFLOW_ENTITY_NAMES = List.of(
            "EMPLOYE",
            "RH_EMPLOYE",
            EmployeEntity.class.getSimpleName(),
            EmployeEntity.class.getName()
    );

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.sodepa.erp.authentication.application.ports.KeycloakProvisioningPort keycloakProvisioningPort;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.sodepa.erp.authentication.infrastructure.adapter.MotsDePasseProvisoires motsDePasseProvisoires;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private CodeSequenceService codeSequenceService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.sodepa.erp.messagerie.application.AdressesMessagerie adressesMessagerie;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.sodepa.erp.messagerie.application.BoitesMessagerie boitesMessagerie;

    /**
     * Adresse du compte de l'employé, qui est aussi celle de sa boîte
     * professionnelle : celle saisie au recrutement, qui doit alors être sous
     * le domaine de la messagerie et libre, ou à défaut celle proposée pour
     * son nom ({@code prenom.nom@sodepa.cm}, un numéro pour un homonyme).
     */
    private String adresseDuCompte(CreerEmployeRequest req) {
        if (adressesMessagerie == null) {
            return emailDuCompte(req);
        }
        return (req.getEmail() != null && !req.getEmail().isBlank())
                ? adressesMessagerie.exigerAdresseValable(req.getEmail())
                : adressesMessagerie.proposer(req.getPrenom(), req.getNom());
    }

    /**
     * E-mail du compte que recevra l'employé : celui saisi, ou à défaut
     * {@code prenom.nom@sodepa.cm}.
     */
    private static String emailDuCompte(CreerEmployeRequest req) {
        String prenom = req.getPrenom() != null ? req.getPrenom().trim() : "";
        String nom = req.getNom() != null ? req.getNom().trim() : "";
        return (req.getEmail() != null && !req.getEmail().isBlank())
                ? req.getEmail().trim().toLowerCase()
                : (prenom.toLowerCase().replaceAll("\\s+", ".") + "."
                        + nom.toLowerCase().replaceAll("\\s+", ".") + "@sodepa.cm");
    }

    /**
     * Refuse un recrutement dont l'e-mail appartient déjà à un compte
     * (RG-HAB-002) : un employé reçoit toujours un compte neuf. Réutiliser le
     * compte existant ferait d'un compte hors employé (consultant, auditeur)
     * celui d'un employé, ou donnerait à un employé le compte d'un autre.
     */
    private void exigerEmailLibre(String email) {
        if (userRepository.findByEmail(email).isPresent()) {
            throw new ConflitMetierException("EMAIL_DEJA_UTILISE",
                    "Cet e-mail appartient déjà à un compte : un employé reçoit toujours un compte neuf. Saisissez un autre e-mail.");
        }
    }

    /**
     * Crée le compte de l'employé, à la validation de son recrutement :
     * toujours neuf, de nature {@code EMPLOYE}, sans aucun droit propre. Ses
     * droits viendront du poste auquel il sera affecté (RG-HAB-002, RG-HAB-005).
     */
    private UtilisateurEntity creerCompteEmploye(CreerEmployeRequest req) {
        String prenomClean = req.getPrenom() != null ? req.getPrenom().trim() : "";
        String nomClean = req.getNom() != null ? req.getNom().trim() : "";
        String email = adresseDuCompte(req);
        exigerEmailLibre(email);

        String username = email.split("@")[0].replaceAll("[^a-zA-Z0-9._-]", "");
        if (userRepository.findByUsername(username).isPresent()) {
            username = username + "." + CodeSequenceService.nextOrCount(codeSequenceService, "seq_code_employe", employeRepository::count);
        }
        UUID userId = UUID.randomUUID();
        // Le courriel ne part que vers une adresse saisie au recrutement : celle
        // que fabrique `emailDuCompte` à défaut n'existe peut-être pas. Une
        // adresse professionnelle ne se lit qu'une fois connecté : le mot de
        // passe provisoire est alors remis par un administrateur.
        boolean saisie = req.getEmail() != null && !req.getEmail().isBlank();
        String adresseSaisie = saisie && (adressesMessagerie == null || !adressesMessagerie.professionnelle(email))
                ? email : null;
        UUID iamId = provisionKeycloakSafe(userId, username, email, prenomClean, nomClean, adresseSaisie);
        UtilisateurEntity u = UtilisateurEntity.builder()
                .id(userId)
                .natureCompte(NatureCompte.EMPLOYE)
                .username(username)
                .nom(nomClean)
                .prenom(prenomClean)
                .email(email)
                .iam(iamId)
                .photoProfile("")
                .actif(true)
                .telephones(req.getTelephone() != null && !req.getTelephone().isBlank()
                        ? java.util.Set.of(req.getTelephone().trim())
                        : java.util.Collections.emptySet())
                .build();
        UtilisateurEntity compte = userRepository.save(u);
        if (boitesMessagerie != null && adressesMessagerie != null && adressesMessagerie.professionnelle(email)) {
            boitesMessagerie.preparerBoitePersonnelle(compte);
        }
        return compte;
    }

    /**
     * Provisionne l'utilisateur dans Keycloak si disponible, avec repli sur un UUID technique local.
     *
     * <p>Le compte reçoit un mot de passe provisoire qui lui est propre (#219),
     * envoyé à {@code adresseEnvoi} après la validation ; sans adresse, un
     * administrateur le remet depuis l'écran Comptes.</p>
     */
    private UUID provisionKeycloakSafe(UUID userId, String username, String email, String prenom, String nom,
                                      String adresseEnvoi) {
        if (keycloakProvisioningPort == null || motsDePasseProvisoires == null) {
            return userId;
        }
        try {
            var motDePasse = motsDePasseProvisoires.nouveau();
            UUID iamId = keycloakProvisioningPort.createKeycloakUser(userId, username, email, prenom, nom, true,
                    motDePasse);
            motsDePasseProvisoires.envoyer(adresseEnvoi, (prenom + " " + nom).trim(), username, motDePasse.valeur());
            return iamId != null ? iamId : userId;
        } catch (Exception e) {
            log.warn("Provisionnement Keycloak indisponible pour {} ({}), utilisation d'un IAM technique local", username, e.getMessage());
            return userId;
        }
    }

    public boolean canValidate(Permissions permission) {
        try {
            utilsService.hasPermission(permission);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @Transactional(readOnly = true)
    public List<GrilleSalarialeResponse> getGrilleSalariale() {
        utilsService.hasPermission(Permissions.VIEW_EMPLOYE);
        return grilleSalarialeRepository.findByOrderByCategorieAscEchelonAsc().stream()
                .map(this::mapToGrilleResponse)
                .collect(Collectors.toList());
    }

    /** Les employés en fonction, à choisir pour les affecter à un poste. */
    @Transactional(readOnly = true)
    public List<EmployeChoixResponse> employesAAffecter() {
        utilsService.hasPermission(Permissions.CREATE_AFFECTATION);
        return employesEnFonction();
    }

    /** Les employés en fonction, à choisir pour proposer leur reclassement. */
    @Transactional(readOnly = true)
    public List<EmployeChoixResponse> employesAReclasser() {
        utilsService.hasPermission(Permissions.MANAGE_FORMATION);
        return employesEnFonction();
    }

    /** Nombre maximal d'employés que rend une recherche dans les listes à choisir. */
    public static final int LIMITE_CHOIX = 50;

    /**
     * Les employés en fonction à choisir pour un reclassement ou une
     * inscription en formation, filtrés : matricule, nom ou prénom contenant
     * la recherche, sans tenir compte de la casse ni des accents ; toutes si
     * elle est vide. Au plus {@code limite} (de 1 à {@value #LIMITE_CHOIX},
     * {@value #LIMITE_CHOIX} à défaut).
     */
    @Transactional(readOnly = true)
    public List<EmployeChoixResponse> employesAReclasser(String recherche, Integer limite) {
        utilsService.hasPermission(Permissions.MANAGE_FORMATION);
        String filtre = com.sodepa.erp.share.doublons.CleMetier.normaliser(recherche);
        int max = limite == null ? LIMITE_CHOIX : Math.clamp(limite, 1, LIMITE_CHOIX);
        List<EmployeEntity> employes = employeRepository.findByStatutActivite(StatutActivite.EN_FONCTION).stream()
                .filter(e -> filtre.isEmpty() || correspond(e, filtre))
                .sorted(java.util.Comparator.comparing((EmployeEntity e) -> e.getPrenom() + " " + e.getNom(),
                        String.CASE_INSENSITIVE_ORDER))
                .limit(max)
                .toList();
        Map<UUID, PosteEntity> postes = postesOccupes.postesActuels(employes.stream().map(EmployeEntity::getId).toList());
        return employes.stream().map(e -> mapToChoix(e, postes.get(e.getId()))).toList();
    }

    /** Matricule, nom, prénom, « prénom nom » ou « nom prénom » contenant la recherche normalisée. */
    private static boolean correspond(EmployeEntity e, String filtre) {
        String prenom = com.sodepa.erp.share.doublons.CleMetier.normaliser(e.getPrenom());
        String nom = com.sodepa.erp.share.doublons.CleMetier.normaliser(e.getNom());
        return com.sodepa.erp.share.doublons.CleMetier.normaliser(e.getMatricule()).contains(filtre)
                || (prenom + " " + nom).contains(filtre)
                || (nom + " " + prenom).contains(filtre);
    }

    private List<EmployeChoixResponse> employesEnFonction() {
        List<EmployeEntity> employes = employeRepository.findByStatutActivite(StatutActivite.EN_FONCTION);
        Map<UUID, PosteEntity> postes = postesOccupes.postesActuels(
                employes.stream().map(EmployeEntity::getId).toList());
        return employes.stream()
                .map(e -> mapToChoix(e, postes.get(e.getId())))
                .sorted(java.util.Comparator.comparing(EmployeChoixResponse::nomComplet, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private static EmployeChoixResponse mapToChoix(EmployeEntity e, PosteEntity poste) {
        UniteOrganisationnelleEntity unite = e.getUniteOrganisationnelle();
        return new EmployeChoixResponse(
                e.getId(),
                e.getUtilisateur() != null ? e.getUtilisateur().getId() : null,
                e.getMatricule(),
                e.getPrenom() + " " + e.getNom(),
                poste != null ? poste.getId() : null,
                poste != null ? poste.getIntitule() : null,
                unite != null ? unite.getId() : null,
                unite != null ? unite.getIntitule() : null);
    }

    /** Salaire, banque et numéro CNPS ne se lisent que dans le dossier ({@code VIEW_EMPLOYE}). */
    private static void masquerDonneesSensibles(EmployeResponse employe) {
        employe.setSalaireBase(null);
        employe.setTauxHoraire(null);
        employe.setCompteBancaireRib(null);
        employe.setBanqueNom(null);
        employe.setNumeroCnps(null);
    }

    @Transactional
    public List<EmployeResponse> listerEmployes(UUID uniteId, StatutActivite statut, String recherche) {
        utilsService.hasPermission(Permissions.LIST_EMPLOYE);

        Map<UUID, WorkflowInstanceEntity> activeById = workflowStateService.findActiveInstancesByEntityUuid(EMPLOYE_WORKFLOW_ENTITY_NAMES);
        java.util.Set<UUID> materializedIds = new java.util.HashSet<>();
        List<EmployeResponse> responses = new java.util.ArrayList<>();

        List<EmployeEntity> sourceList;
        if (uniteId != null) {
            sourceList = employeRepository.findByUniteOrganisationnelleId(uniteId);
        } else if (statut != null) {
            sourceList = employeRepository.findByStatutActivite(statut);
        } else {
            sourceList = employeRepository.findAll();
        }

        // Postes actuels de toute la liste en une requête.
        Map<UUID, PosteEntity> postesActuels = postesOccupes.postesActuels(sourceList.stream().map(EmployeEntity::getId).toList());
        for (EmployeEntity e : sourceList) {
            materializedIds.add(e.getId());
            boolean matchUnite = uniteId == null || (e.getUniteOrganisationnelle() != null && e.getUniteOrganisationnelle().getId().equals(uniteId));
            boolean matchStatut = statut == null || e.getStatutActivite() == statut;
            boolean matchSearch = matchesEmployeSearch(e.getNom(), e.getPrenom(), e.getMatricule(), recherche);
            if (!matchUnite || !matchStatut || !matchSearch) {
                continue;
            }
            EmployeResponse res = mapToEmployeResponse(e, postesActuels.get(e.getId()));
            WorkflowInstanceEntity activeWf = activeById.get(e.getId());
            if (activeWf != null) {
                enrichirEmployeAvecWorkflow(res, activeWf);
            }
            responses.add(res);
        }

        // Employés en cours de recrutement (ClickHouse / Outbox, pas encore matérialisés dans rh_employes)
        for (Map.Entry<UUID, WorkflowInstanceEntity> entry : activeById.entrySet()) {
            if (materializedIds.contains(entry.getKey())) {
                continue;
            }
            WorkflowInstanceEntity wf = entry.getValue();
            WorkflowCurrentDataResponse current = workflowStateService.getCachedCurrentData(wf);
            Map<String, Object> data = current.getData() != null ? current.getData() : new java.util.LinkedHashMap<>();
            EmployeResponse draft = buildDraftEmployeFromWorkflow(entry.getKey(), wf, data, current);
            boolean matchUnite = uniteId == null || uniteId.equals(draft.getUniteId());
            boolean matchStatut = statut == null || statut == draft.getStatutActivite();
            boolean matchSearch = matchesEmployeSearch(draft.getNom(), draft.getPrenom(), draft.getMatricule(), recherche);
            if (matchUnite && matchStatut && matchSearch) {
                responses.add(draft);
            }
        }

        responses.forEach(RhService::masquerDonneesSensibles);
        return responses;
    }

    @Transactional
    public EmployeResponse getEmployeById(UUID id) {
        utilsService.hasPermission(Permissions.VIEW_EMPLOYE);
        java.util.Optional<EmployeEntity> opt = employeRepository.findById(id);
        java.util.Optional<WorkflowInstanceEntity> activeWfOpt = workflowStateService.findActiveInstanceForEntity(EMPLOYE_WORKFLOW_ENTITY_NAMES, id);
        if (opt.isPresent()) {
            EmployeResponse res = mapToEmployeResponse(opt.get());
            activeWfOpt.ifPresent(wf -> enrichirEmployeAvecWorkflow(res, wf));
            return res;
        }
        if (activeWfOpt.isPresent()) {
            WorkflowInstanceEntity wf = activeWfOpt.get();
            WorkflowCurrentDataResponse current = workflowStateService.getCurrentData(wf);
            Map<String, Object> data = current.getData() != null ? current.getData() : new java.util.LinkedHashMap<>();
            return buildDraftEmployeFromWorkflow(id, wf, data, current);
        }
        throw new IllegalArgumentException("Employé introuvable avec l'ID: " + id);
    }

    @Transactional
    public EmployeResponse getEmployeByMatricule(String matricule) {
        utilsService.hasPermission(Permissions.VIEW_EMPLOYE);
        java.util.Optional<EmployeEntity> opt = employeRepository.findByMatricule(matricule);
        if (opt.isPresent()) {
            EmployeEntity e = opt.get();
            EmployeResponse res = mapToEmployeResponse(e);
            workflowStateService.findActiveInstanceForEntity(EMPLOYE_WORKFLOW_ENTITY_NAMES, e.getId())
                    .ifPresent(wf -> enrichirEmployeAvecWorkflow(res, wf));
            return res;
        }
        if (matricule != null && !matricule.isBlank()) {
            Map<UUID, WorkflowInstanceEntity> activeById = workflowStateService.findActiveInstancesByEntityUuid(EMPLOYE_WORKFLOW_ENTITY_NAMES);
            for (Map.Entry<UUID, WorkflowInstanceEntity> entry : activeById.entrySet()) {
                WorkflowCurrentDataResponse current = workflowStateService.getCachedCurrentData(entry.getValue());
                Map<String, Object> data = current.getData() != null ? current.getData() : new java.util.LinkedHashMap<>();
                if (matricule.equalsIgnoreCase(asString(data.get("matricule")))) {
                    return buildDraftEmployeFromWorkflow(entry.getKey(), entry.getValue(), data, current);
                }
            }
        }
        throw new IllegalArgumentException("Employé introuvable avec le matricule: " + matricule);
    }

    /**
     * Dossier de la personne connectée. Lire son propre dossier ne demande aucune
     * habilitation : c'est le pendant de {@code /paie/mes-bulletins}, et la seule
     * façon de le lire sans {@code VIEW_EMPLOYE}, qui ouvre tous les dossiers.
     */
    @Transactional(readOnly = true)
    public EmployeResponse monDossier() {
        return mapToEmployeResponse(employeDeLaSession());
    }

    /** Contrats de travail de la personne connectée, même raison que {@link #monDossier()}. */
    @Transactional(readOnly = true)
    public List<ContratTravailResponse> mesContrats() {
        return contratTravailRepository.findByEmployeId(employeDeLaSession().getId()).stream()
                .map(this::mapToContratResponse)
                .collect(Collectors.toList());
    }

    /** Employé rattaché au compte du jeton ; 404 pour un compte sans dossier (administrateurs racines). */
    private EmployeEntity employeDeLaSession() {
        UUID utilisateurId = utilsService.getCurrentUserIdOrNull();
        return (utilisateurId == null ? java.util.Optional.<EmployeEntity>empty()
                : employeRepository.findByUtilisateurId(utilisateurId))
                .orElseThrow(() -> new RessourceIntrouvableException(
                        "Aucun dossier du personnel n'est rattaché à votre compte."));
    }

    @Transactional
    public EmployeResponse creerEmploye(CreerEmployeRequest req) {
        utilsService.hasPermission(Permissions.CREATE_EMPLOYE);

        // Contrôles : refus sous leur champ, employé de même identité (doublon probable, à motiver).
        SignalementDoublon doublon = controleCreation.exiger(regleEmploye, req, req.getMotifDoublon());

        // Identifiants et état initial, sans écriture métier : le matricule et le
        // numéro de contrat sont attribués à la création réelle.
        UUID employeId = UUID.randomUUID();
        Map<String, Object> payload = chargeRecrutement(req, employeId);

        // Le circuit est celui que la configuration attache au type EMPLOYE, comme pour toute entité.
        UUID ticketUuid = workflowService.submitChange(
                MakerCheckerEntityName.EMPLOYE,
                employeId.toString(),
                payload,
                MakerCheckerOperationType.CREATE,
                null,
                doublon
        );

        WorkflowInstanceEntity activeWf = workflowStateService
                .findActiveInstanceForEntity(EMPLOYE_WORKFLOW_ENTITY_NAMES, employeId)
                .orElse(null);
        UUID wfInstanceId = activeWf != null ? activeWf.getId() : null;

        trackClickHouse(MakerCheckerEntityName.EMPLOYE.name(), employeId.toString(), Map.of(
                "action", "SOUMISSION_CREATION_EMPLOYE_WORKFLOW",
                "nom", String.valueOf(req.getNom()),
                "prenom", String.valueOf(req.getPrenom()),
                "ticketMakerChecker", String.valueOf(ticketUuid),
                "workflowInstanceId", wfInstanceId != null ? wfInstanceId.toString() : "N/A"
        ));

        EmployeResponse draftResp = buildDraftEmployeFromWorkflow(employeId, activeWf, payload, null);
        draftResp.setMakerCheckerTicketId(ticketUuid);
        log.info("Dossier recrutement {} initié sans écriture anticipée PostgreSQL (Instance: {})",
                employeId, wfInstanceId);
        return draftResp;
    }

    /** Contrôle un recrutement sans rien écrire : refus champ par champ, employé de même identité. */
    @Transactional(readOnly = true)
    public VerificationCreation verifierCreationEmploye(CreerEmployeRequest req) {
        utilsService.hasPermission(Permissions.CREATE_EMPLOYE);
        return controleCreation.verifier(regleEmploye, req);
    }

    /**
     * Règles d'un recrutement, chacune sous son champ, sans rien écrire : e-mail
     * du compte valable et libre (le compte de l'employé sera neuf, RG-HAB-002),
     * échelon de la grille, unité existante. Le doublon relève de la clé de
     * {@link RegleCreationEmploye}.
     */
    @Transactional(readOnly = true)
    public void controlerCreationEmploye(CreerEmployeRequest req, Constats constats) {
        constats.verifier("email", () -> exigerEmailLibre(adresseDuCompte(req)));
        if (req.getCategorie() == null || req.getEchelon() == null || req.getEchelon().isBlank()
                || grilleSalarialeRepository.findByCategorieAndEchelon(req.getCategorie(),
                        req.getEchelon().toUpperCase().trim()).isEmpty()) {
            constats.refuser("echelon", "ECHELON_INVALIDE",
                    "Échelon " + req.getEchelon() + " invalide pour la catégorie " + req.getCategorie());
        }
        if (req.getUniteOrganisationnelleId() != null
                && uniteRepository.findById(req.getUniteOrganisationnelleId()).isEmpty()) {
            constats.refuser("uniteOrganisationnelleId", "UNITE_INTROUVABLE", "Unité organisationnelle introuvable");
        }
    }

    /**
     * Contenu d'un recrutement contrôlé : éléments de la grille. Le matricule et
     * le numéro de contrat sont attribués à la création réelle.
     */
    private Map<String, Object> chargeRecrutement(CreerEmployeRequest req, UUID employeId) {
        // Pas de poste : l'affectation est une étape distincte, dans l'organigramme (RG-HAB-004).
        GrilleSalarialeEntity grille = grilleSalarialeRepository
                .findByCategorieAndEchelon(req.getCategorie(), req.getEchelon().toUpperCase().trim())
                .orElseThrow(() -> new RequeteInvalideException("ECHELON_INVALIDE",
                        "Échelon " + req.getEchelon() + " invalide pour la catégorie " + req.getCategorie()));
        UniteOrganisationnelleEntity unite = req.getUniteOrganisationnelleId() != null
                ? uniteRepository.findById(req.getUniteOrganisationnelleId()).orElse(null)
                : null;

        UUID contratId = UUID.randomUUID();
        TypeContrat typeContrat = req.getTypeContrat() != null ? req.getTypeContrat() : TypeContrat.CDI;

        Map<String, Object> payload = new java.util.LinkedHashMap<>(objectMapper.convertValue(req, Map.class));
        payload.remove("motifDoublon");
        payload.put("id", employeId.toString());
        payload.put("contratId", contratId.toString());
        payload.put("typeContrat", typeContrat.name());
        payload.put("statutActivite", StatutActivite.EN_FONCTION.name());
        payload.put("statutContrat", StatutContrat.EN_ATTENTE_VALIDATION.name());
        payload.put("grilleSalarialeId", grille.getId().toString());
        payload.put("categorie", grille.getCategorie());
        payload.put("echelon", grille.getEchelon());
        payload.put("groupe", grille.getGroupe());
        payload.put("salaireBase", grille.getSalaireBase());
        payload.put("tauxHoraire", grille.getTauxHoraire());
        if (unite != null) {
            payload.put("uniteCode", unite.getCode());
            payload.put("uniteIntitule", unite.getIntitule());
        }
        return payload;
    }

    /**
     * Recrute un employé au terme d'un circuit de validation, qui tient lieu
     * de demande : mêmes contrôles et mêmes numéros qu'à la soumission, puis la
     * finalisation d'un recrutement approuvé (compte neuf, Keycloak, boîte
     * professionnelle, dossier et contrat signé).
     *
     * @param instanceId circuit qui a approuvé le recrutement
     * @param checkerId  compte qui a approuvé le circuit en dernier
     * @return identifiant de l'employé créé
     */
    @Transactional
    public UUID creerEmployeDepuisCircuit(CreerEmployeRequest req, UUID instanceId, UUID checkerId) {
        UUID employeId = UUID.randomUUID();
        Map<String, Object> payload = chargeRecrutement(req, employeId);
        if (instanceId != null) {
            payload.put("workflowInstanceId", instanceId.toString());
        }
        finaliserRecrutement(employeId, null, checkerId, payload);
        return employeId;
    }

    @Transactional
    public EmployeResponse modifierEmploye(UUID id, ModifierEmployeRequest req) {
        utilsService.hasPermission(Permissions.UPDATE_EMPLOYE);
        EmployeEntity entity = employeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Employé introuvable avec l'ID: " + id));

        if (workflowStateService.findActiveInstanceForEntity(EMPLOYE_WORKFLOW_ENTITY_NAMES, id).isPresent()) {
            throw new ConflitMetierException("Une demande de modification est déjà en cours de validation pour cet employé.");
        }

        Map<String, Object> payload = new java.util.LinkedHashMap<>(objectMapper.convertValue(req, Map.class));
        payload.put("id", id.toString());

        UUID uuid = workflowService.submitChange(
                MakerCheckerEntityName.EMPLOYE,
                id.toString(),
                payload,
                MakerCheckerOperationType.UPDATE
        );
        log.info("Modification employé soumise au workflow (ClickHouse State Store): {} (Ticket: {})", entity.getMatricule(), uuid);

        trackClickHouse(MakerCheckerEntityName.EMPLOYE.name(), id.toString(), Map.of(
                "action", "SOUMISSION_MODIFIER_EMPLOYE",
                "matricule", entity.getMatricule(),
                "ticket", uuid.toString()
        ));

        EmployeResponse response = mapToEmployeResponse(entity);
        workflowStateService.findActiveInstanceForEntity(EMPLOYE_WORKFLOW_ENTITY_NAMES, id)
                .ifPresent(wf -> enrichirEmployeAvecWorkflow(response, wf));
        return response;
    }

    @Transactional
    public void supprimerEmploye(UUID id) {
        utilsService.hasPermission(Permissions.DELETE_EMPLOYE);
        EmployeEntity entity = employeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Employé introuvable avec l'ID: " + id));

        if (workflowStateService.findActiveInstanceForEntity(EMPLOYE_WORKFLOW_ENTITY_NAMES, id).isPresent()) {
            throw new ConflitMetierException("Un circuit de validation est déjà en cours pour cet employé.");
        }

        Map<String, Object> payload = Map.of(
                "id", id.toString(),
                "matricule", entity.getMatricule()
        );

        UUID uuid = workflowService.submitChange(
                MakerCheckerEntityName.EMPLOYE,
                id.toString(),
                payload,
                MakerCheckerOperationType.DELETE
        );
        log.info("Suppression employé soumise au workflow (zéro suppression anticipée Postgres): {} (Ticket: {})", entity.getMatricule(), uuid);

        trackClickHouse(MakerCheckerEntityName.EMPLOYE.name(), id.toString(), Map.of(
                "action", "SOUMISSION_SUPPRIMER_EMPLOYE",
                "matricule", entity.getMatricule(),
                "ticket", uuid.toString()
        ));
    }

    @Transactional
    public void validateOrRejectEmploye(ValidateOrRejectSubmissionInput input) {
        utilsService.hasPermission(Permissions.VALIDATE_EMPLOYE);
        MakerCheckerOutput checkerOutput = workflowService.findById(input.id(), MakerCheckerEntityName.EMPLOYE);
        MakerCheckerStatus currentStatus = checkerOutput.status();
        if (currentStatus != MakerCheckerStatus.PENDING) {
            throw new RuntimeException(String.format(
                    "Invalid transition: Cannot transition from %s to %s.", currentStatus, input.decision()));
        }

        UUID checkerId = UUID.fromString(utilsService.getCurrentUserData().userId());
        if (checkerOutput.maker() != null && checkerOutput.maker().id() != null && checkerOutput.maker().id().equals(checkerId)) {
            throw new RuntimeException("A checker cannot vote on their own request.");
        }

        MakerCheckerStatus newStatus;
        if (MakerCheckerStatus.ACCEPTED.equals(input.decision())) {
            newStatus = MakerCheckerStatus.ACCEPTED;
        } else if (MakerCheckerStatus.REJECTED.equals(input.decision())) {
            newStatus = MakerCheckerStatus.REJECTED;
        } else {
            throw new RuntimeException("Invalid decision: " + input.decision());
        }

        workflowService.validate(checkerOutput.id(), checkerOutput.createdAt(), checkerOutput.expiredAt());

        if (MakerCheckerStatus.REJECTED.equals(newStatus)) {
            workflowService.update(checkerOutput.id(), newStatus, input.notes(), checkerId.toString());
            log.info("Opération Employé rejetée par le Checker {}. Ticket: {}", checkerId, checkerOutput.id());
        } else if (MakerCheckerStatus.ACCEPTED.equals(newStatus)) {
            UUID employeId = UUID.fromString(checkerOutput.entityPk());
            if (checkerOutput.checkerOperationType() == MakerCheckerOperationType.CREATE) {
                if (!employeRepository.existsById(employeId)) {
                    creationEmploye(checkerOutput.payload(), employeId);
                }
            } else if (checkerOutput.checkerOperationType() == MakerCheckerOperationType.UPDATE) {
                updateEmploye(checkerOutput.payload(), employeId);
            } else if (checkerOutput.checkerOperationType() == MakerCheckerOperationType.DELETE) {
                deleteEmploye(employeId);
            }
            workflowService.update(checkerOutput.id(), input.decision(), input.notes(), checkerId.toString());
            log.info("Opération Employé approuvée par le Checker {}. Ticket: {}, Employé PK: {}", checkerId, checkerOutput.id(), employeId);
        }
    }

    private <T> T convertPayloadSafe(Map<String, Object> payload, Class<T> targetClass) {
        return objectMapper.copy()
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
                .convertValue(payload, targetClass);
    }

    /**
     * Crée l'employé d'un recrutement approuvé. Le matricule {@code SDP-AAAA-NNNN}
     * vient de la séquence {@code seq_code_employe} ; une demande soumise avant
     * l'attribution à la création porte encore le sien, gardé s'il est libre.
     */
    private EmployeEntity creationEmploye(Map<String, Object> payload, UUID employeId) {
        CreerEmployeRequest req = convertPayloadSafe(payload, CreerEmployeRequest.class);
        controleCreation.exigerALaCreation(regleEmploye, req);
        String matricule = asString(payload.get("matricule"));
        if (matricule == null || matricule.isBlank() || employeRepository.findByMatricule(matricule).isPresent()) {
            long seq = CodeSequenceService.nextOrCount(codeSequenceService, "seq_code_employe", employeRepository::count);
            matricule = String.format("SDP-%d-%04d", LocalDate.now().getYear(), seq);
            while (employeRepository.findByMatricule(matricule).isPresent()) {
                seq++;
                matricule = String.format("SDP-%d-%04d", LocalDate.now().getYear(), seq);
            }
        }

        UtilisateurEntity utilisateur = creerCompteEmploye(req);

        GrilleSalarialeEntity grille = null;
        UUID grilleId = parseUuidSafe(asString(payload.get("grilleSalarialeId")));
        if (grilleId != null) {
            grille = grilleSalarialeRepository.findById(grilleId).orElse(null);
        }
        if (grille == null && req.getCategorie() != null && req.getEchelon() != null) {
            grille = grilleSalarialeRepository
                    .findByCategorieAndEchelon(req.getCategorie(), req.getEchelon().toUpperCase().trim())
                    .orElse(null);
        }

        UniteOrganisationnelleEntity unite = null;
        if (req.getUniteOrganisationnelleId() != null) {
            unite = uniteRepository.findById(req.getUniteOrganisationnelleId()).orElse(null);
        }

        EmployeEntity entity = EmployeEntity.builder()
                .id(employeId)
                .matricule(matricule)
                .nom(req.getNom() != null ? req.getNom().trim() : "")
                .prenom(req.getPrenom() != null ? req.getPrenom().trim() : "")
                .sexe(req.getSexe())
                .dateNaissance(req.getDateNaissance())
                .lieuNaissance(req.getLieuNaissance())
                .situationMatrimoniale(req.getSituationMatrimoniale() != null ? req.getSituationMatrimoniale() : SituationMatrimoniale.CELIBATAIRE)
                .nombreEnfantsACharge(req.getNombreEnfantsACharge() != null ? req.getNombreEnfantsACharge() : 0)
                .email(req.getEmail() != null && !req.getEmail().isBlank() ? req.getEmail().trim() : (utilisateur != null ? utilisateur.getEmail() : null))
                .telephone(req.getTelephone())
                .adresse(req.getAdresse())
                .numeroCnps(req.getNumeroCnps())
                .compteBancaireRib(req.getCompteBancaireRib())
                .banqueNom(req.getBanqueNom())
                .typeContrat(req.getTypeContrat() != null ? req.getTypeContrat() : TypeContrat.CDI)
                .dateEmbauche(req.getDateEmbauche() != null ? req.getDateEmbauche() : LocalDate.now())
                .dateFinEssai(req.getDateFinEssai())
                .dateFinContrat(req.getDateFinContrat())
                .statutActivite(StatutActivite.EN_FONCTION)
                .uniteOrganisationnelle(unite)
                .grilleSalariale(grille)
                .utilisateur(utilisateur)
                .build();

        EmployeEntity saved = employeRepository.save(entity);

        if (contratTravailRepository.findFirstByEmployeIdOrderByDateCreationDesc(employeId).isEmpty()) {
            UUID contratId = parseUuidSafe(asString(payload.get("contratId")));
            if (contratId == null) {
                contratId = UUID.randomUUID();
            }
            String numeroContrat = asString(payload.get("numeroContrat"));
            if (numeroContrat == null || numeroContrat.isBlank() || contratTravailRepository.findByNumeroContrat(numeroContrat).isPresent()) {
                long cSeq = CodeSequenceService.nextOrCount(codeSequenceService, "seq_code_contrat_travail", contratTravailRepository::count);
                numeroContrat = String.format("CT-%d-%04d", LocalDate.now().getYear(), cSeq);
                while (contratTravailRepository.findByNumeroContrat(numeroContrat).isPresent()) {
                    cSeq++;
                    numeroContrat = String.format("CT-%d-%04d", LocalDate.now().getYear(), cSeq);
                }
            }
            UUID wfId = workflowStateService.findActiveInstanceForEntity(EMPLOYE_WORKFLOW_ENTITY_NAMES, employeId)
                    .map(WorkflowInstanceEntity::getId)
                    .orElse(parseUuidSafe(asString(payload.get("workflowInstanceId"))));
            UUID ticketId = parseUuidSafe(asString(payload.get("makerCheckerRequestId")));

            ContratTravailEntity contrat = ContratTravailEntity.builder()
                    .id(contratId)
                    .numeroContrat(numeroContrat)
                    .employe(saved)
                    .typeContrat(saved.getTypeContrat())
                    .statut(StatutContrat.APPROUVE_DG)
                    .dateDebut(saved.getDateEmbauche())
                    .dateFinEssai(saved.getDateFinEssai())
                    .dateFinContrat(saved.getDateFinContrat())
                    .categorie(grille != null ? grille.getCategorie() : req.getCategorie())
                    .echelon(grille != null ? grille.getEchelon() : req.getEchelon())
                    .salaireBase(grille != null ? grille.getSalaireBase() : null)
                    .uniteOrganisationnelle(unite)
                    .signeParDg(true)
                    .dateSignatureDg(LocalDate.now())
                    .referenceNoteServiceDg(asString(payload.get("referenceNoteServiceDg")))
                    .workflowInstanceId(wfId)
                    .makerCheckerTicketId(ticketId)
                    .build();
            contratTravailRepository.save(contrat);
        }

        log.info("Employé et contrat matérialisés en PostgreSQL à l'approbation finale: {} ({})", saved.getId(), saved.getMatricule());
        return saved;
    }

    private EmployeEntity updateEmploye(Map<String, Object> payload, UUID employeId) {
        ModifierEmployeRequest req = convertPayloadSafe(payload, ModifierEmployeRequest.class);
        EmployeEntity entity = employeRepository.findById(employeId)
                .orElseThrow(() -> new IllegalArgumentException("Employé introuvable avec l'ID: " + employeId));

        if (req.getNom() != null && !req.getNom().isBlank()) entity.setNom(req.getNom().trim());
        if (req.getPrenom() != null && !req.getPrenom().isBlank()) entity.setPrenom(req.getPrenom().trim());
        if (req.getSituationMatrimoniale() != null) entity.setSituationMatrimoniale(req.getSituationMatrimoniale());
        if (req.getNombreEnfantsACharge() != null) entity.setNombreEnfantsACharge(req.getNombreEnfantsACharge());
        if (req.getEmail() != null) entity.setEmail(req.getEmail());
        if (req.getTelephone() != null) entity.setTelephone(req.getTelephone());
        if (req.getAdresse() != null) entity.setAdresse(req.getAdresse());
        if (req.getNumeroCnps() != null) entity.setNumeroCnps(req.getNumeroCnps());
        if (req.getCompteBancaireRib() != null) entity.setCompteBancaireRib(req.getCompteBancaireRib());
        if (req.getBanqueNom() != null) entity.setBanqueNom(req.getBanqueNom());
        if (req.getTypeContrat() != null) entity.setTypeContrat(req.getTypeContrat());
        if (req.getStatutActivite() != null) entity.setStatutActivite(req.getStatutActivite());
        if (req.getDateFinEssai() != null) entity.setDateFinEssai(req.getDateFinEssai());
        if (req.getDateFinContrat() != null) entity.setDateFinContrat(req.getDateFinContrat());

        if (req.getUniteOrganisationnelleId() != null) {
            UniteOrganisationnelleEntity u = uniteRepository.findById(req.getUniteOrganisationnelleId())
                    .orElseThrow(() -> new IllegalArgumentException("Unité organisationnelle introuvable"));
            entity.setUniteOrganisationnelle(u);
        }

        if (req.getCategorie() != null && req.getEchelon() != null) {
            GrilleSalarialeEntity g = grilleSalarialeRepository
                    .findByCategorieAndEchelon(req.getCategorie(), req.getEchelon().toUpperCase().trim())
                    .orElseThrow(() -> new IllegalArgumentException("Échelon invalide"));
            entity.setGrilleSalariale(g);
        }

        return employeRepository.save(entity);
    }

    private void deleteEmploye(UUID employeId) {
        employeRepository.findById(employeId).ifPresent(employeRepository::delete);
    }

    // ==========================================
    // PERMISSIONS DÉROGÉES (DG / DIRECTION)
    // ==========================================

    @Transactional
    public DerogationPermissionResponse accorderDerogation(AccorderDerogationRequest req) {
        utilsService.hasPermission(Permissions.CREATE_DEROGATION);
        SignalementDoublon doublon = controleCreation.exiger(regleDerogation, req, req.getMotifDoublon());
        UtilisateurEntity beneficiaire = verifierDerogation(req);

        String accordeParId = null;
        try {
            accordeParId = utilsService.getCurrentUserData().userId();
        } catch (Exception ignored) {
        }

        UUID id = UUID.randomUUID();
        Map<String, Object> payload = new java.util.HashMap<>(objectMapper.convertValue(req, Map.class));
        payload.remove("motifDoublon");
        payload.put("id", id.toString());
        payload.put("accordeParId", accordeParId);

        UUID uuid = workflowService.submitChange(
                MakerCheckerEntityName.DEROGATION_PERMISSION,
                id.toString(),
                payload,
                MakerCheckerOperationType.CREATE,
                null,
                doublon
        );
        log.info("Octroi de dérogation soumis au Maker-Checker pour {} (Ticket: {})", beneficiaire.getUsername(), uuid);

        trackClickHouse(MakerCheckerEntityName.DEROGATION_PERMISSION.name(), id.toString(), Map.of(
                "action", "SOUMISSION_ACCORDER_DEROGATION",
                "beneficiaire", beneficiaire.getUsername(),
                "permission", req.getPermission().name(),
                "ticket", String.valueOf(uuid)
        ));

        return derogationPermissionRepository.findById(id)
                .map(this::mapToDerogationResponse)
                .orElseGet(() -> DerogationPermissionResponse.builder()
                        .id(id)
                        .utilisateurId(beneficiaire.getId())
                        .username(beneficiaire.getUsername())
                        .nomComplet(beneficiaire.getNom() + " " + beneficiaire.getPrenom())
                        .permission(req.getPermission())
                        .dateDebut(req.getDateDebut())
                        .dateFin(req.getDateFin())
                        .statut(StatutDerogation.ACTIVE)
                        .motif(req.getMotif())
                        .referenceDecision(req.getReferenceDecision())
                        .accordeParNom("Direction Générale")
                        .dateCreation(Instant.now())
                        .build());
    }

    /** Contrôle un octroi de dérogation sans rien écrire : refus champ par champ, dérogation en cours identique. */
    @Transactional(readOnly = true)
    public VerificationCreation verifierCreationDerogation(AccorderDerogationRequest req) {
        utilsService.hasPermission(Permissions.CREATE_DEROGATION);
        return controleCreation.verifier(regleDerogation, req);
    }

    /**
     * Règles d'un octroi de dérogation, chacune sous son champ, sans rien
     * écrire : période cohérente, bénéficiaire existant et hors comptes racines.
     * Le doublon relève de la clé de {@link RegleCreationDerogation}.
     */
    @Transactional(readOnly = true)
    public void controlerCreationDerogation(AccorderDerogationRequest req, Constats constats) {
        if (req.getDateDebut() != null && req.getDateFin() != null && req.getDateFin().isBefore(req.getDateDebut())) {
            constats.refuser("dateFin", "PERIODE_INVALIDE", "La date de fin doit être postérieure à la date de début.");
        }
        constats.verifier("utilisateurId", () -> beneficiaireDeDerogation(req));
    }

    /** Bénéficiaire existant et hors comptes racines ; l'octroi a passé ses règles. */
    private UtilisateurEntity verifierDerogation(AccorderDerogationRequest req) {
        return beneficiaireDeDerogation(req);
    }

    private UtilisateurEntity beneficiaireDeDerogation(AccorderDerogationRequest req) {
        if (req.getUtilisateurId() == null) {
            throw new RequeteInvalideException("BENEFICIAIRE_INTROUVABLE", "Choisissez le bénéficiaire de la dérogation.");
        }
        UtilisateurEntity beneficiaire = userRepository.findById(req.getUtilisateurId())
                .orElseThrow(() -> new RequeteInvalideException("BENEFICIAIRE_INTROUVABLE",
                        "Utilisateur bénéficiaire introuvable: " + req.getUtilisateurId()));
        if ("admin_maker".equalsIgnoreCase(beneficiaire.getUsername()) || "admin_checker".equalsIgnoreCase(beneficiaire.getUsername())) {
            throw new RequeteInvalideException("DEROGATION_COMPTE_RACINE",
                    "Les comptes racines d'initialisation système détiennent déjà tous les privilèges sans dérogation.");
        }
        return beneficiaire;
    }

    /**
     * Accorde une dérogation au terme d'un circuit de validation : mêmes règles
     * qu'à la soumission, même écriture qu'à l'acceptation.
     *
     * @param makerId compte qui a saisi la dérogation, retenu comme auteur de l'octroi
     * @return identifiant de la dérogation créée
     */
    @Transactional
    public UUID accorderDerogationDepuisCircuit(AccorderDerogationRequest req, UUID makerId) {
        UUID id = UUID.randomUUID();
        Map<String, Object> payload = new java.util.HashMap<>(objectMapper.convertValue(req, Map.class));
        payload.remove("motifDoublon");
        payload.put("id", id.toString());
        payload.put("accordeParId", makerId != null ? makerId.toString() : null);
        creationDerogation(payload, id);
        return id;
    }

    @Transactional
    public DerogationPermissionResponse revoquerDerogation(UUID derogationId) {
        utilsService.hasPermission(Permissions.UPDATE_DEROGATION);
        DerogationPermissionEntity der = derogationPermissionRepository.findById(derogationId)
                .orElseThrow(() -> new IllegalArgumentException("Dérogation introuvable avec l'ID: " + derogationId));

        Map<String, Object> payload = Map.of(
                "id", derogationId.toString(),
                "action", "REVOQUER"
        );

        UUID uuid = workflowService.submitChange(
                MakerCheckerEntityName.DEROGATION_PERMISSION,
                derogationId.toString(),
                payload,
                MakerCheckerOperationType.UPDATE
        );
        log.info("Révocation dérogation soumise au Maker-Checker pour {} (Ticket: {})", der.getUtilisateur().getUsername(), uuid);

        trackClickHouse(MakerCheckerEntityName.DEROGATION_PERMISSION.name(), derogationId.toString(), Map.of(
                "action", "SOUMISSION_REVOQUER_DEROGATION",
                "beneficiaire", der.getUtilisateur().getUsername(),
                "ticket", uuid.toString()
        ));

        return mapToDerogationResponse(derogationPermissionRepository.findById(derogationId).orElse(der));
    }

    @Transactional
    public void validateOrRejectDerogation(ValidateOrRejectSubmissionInput input) {
        utilsService.hasPermission(Permissions.VALIDATE_DEROGATION);
        MakerCheckerOutput checkerOutput = workflowService.findById(input.id(), MakerCheckerEntityName.DEROGATION_PERMISSION);
        MakerCheckerStatus currentStatus = checkerOutput.status();
        if (currentStatus != MakerCheckerStatus.PENDING) {
            throw new RuntimeException(String.format(
                    "Invalid transition: Cannot transition from %s to %s.", currentStatus, input.decision()));
        }

        UUID checkerId = UUID.fromString(utilsService.getCurrentUserData().userId());
        if (checkerOutput.maker() != null && checkerOutput.maker().id() != null && checkerOutput.maker().id().equals(checkerId)) {
            throw new RuntimeException("A checker cannot vote on their own request.");
        }

        MakerCheckerStatus newStatus;
        if (MakerCheckerStatus.ACCEPTED.equals(input.decision())) {
            newStatus = MakerCheckerStatus.ACCEPTED;
        } else if (MakerCheckerStatus.REJECTED.equals(input.decision())) {
            newStatus = MakerCheckerStatus.REJECTED;
        } else {
            throw new RuntimeException("Invalid decision: " + input.decision());
        }

        workflowService.validate(checkerOutput.id(), checkerOutput.createdAt(), checkerOutput.expiredAt());

        if (MakerCheckerStatus.REJECTED.equals(newStatus)) {
            workflowService.update(checkerOutput.id(), newStatus, input.notes(), checkerId.toString());
            log.info("Opération Dérogation rejetée par le Checker {}. Ticket: {}", checkerId, checkerOutput.id());
        } else if (MakerCheckerStatus.ACCEPTED.equals(newStatus)) {
            UUID derogationId = UUID.fromString(checkerOutput.entityPk());
            if (checkerOutput.checkerOperationType() == MakerCheckerOperationType.CREATE) {
                creationDerogation(checkerOutput.payload(), derogationId);
            } else if (checkerOutput.checkerOperationType() == MakerCheckerOperationType.UPDATE) {
                updateDerogation(checkerOutput.payload(), derogationId);
            }
            workflowService.update(checkerOutput.id(), input.decision(), input.notes(), checkerId.toString());
            log.info("Opération Dérogation approuvée par le Checker {}. Ticket: {}, Dérogation PK: {}", checkerId, checkerOutput.id(), derogationId);
        }
    }

    private DerogationPermissionEntity creationDerogation(Map<String, Object> payload, UUID derogationId) {
        AccorderDerogationRequest req = convertPayloadSafe(payload, AccorderDerogationRequest.class);
        controleCreation.exigerALaCreation(regleDerogation, req);
        UtilisateurEntity beneficiaire = userRepository.findById(req.getUtilisateurId())
                .orElseThrow(() -> new IllegalArgumentException("Utilisateur bénéficiaire introuvable: " + req.getUtilisateurId()));

        String accordeParId = (String) payload.get("accordeParId");
        UtilisateurEntity accordeur = null;
        if (accordeParId != null) {
            accordeur = userRepository.findById(UUID.fromString(accordeParId)).orElse(null);
        }

        DerogationPermissionEntity derogation = DerogationPermissionEntity.builder()
                .id(derogationId)
                .utilisateur(beneficiaire)
                .permission(req.getPermission())
                .dateDebut(req.getDateDebut())
                .dateFin(req.getDateFin())
                .statut(StatutDerogation.ACTIVE)
                .motif(req.getMotif())
                .referenceDecision(req.getReferenceDecision())
                .accordePar(accordeur)
                .dateCreation(Instant.now())
                .build();

        return derogationPermissionRepository.save(derogation);
    }

    private DerogationPermissionEntity updateDerogation(Map<String, Object> payload, UUID derogationId) {
        DerogationPermissionEntity der = derogationPermissionRepository.findById(derogationId)
                .orElseThrow(() -> new IllegalArgumentException("Dérogation introuvable avec l'ID: " + derogationId));
        der.setStatut(StatutDerogation.REVOQUEE);
        return derogationPermissionRepository.save(der);
    }

    @Transactional(readOnly = true)
    public List<DerogationPermissionResponse> listerDerogations(UUID utilisateurId) {
        utilsService.hasPermission(Permissions.VIEW_DEROGATION);
        List<DerogationPermissionEntity> list = (utilisateurId != null)
                ? derogationPermissionRepository.findByUtilisateurId(utilisateurId)
                : derogationPermissionRepository.findAll();
        return list.stream().map(this::mapToDerogationResponse).collect(Collectors.toList());
    }

    private void trackClickHouse(String entityName, String entityPk, Object payloadObj) {
        try {
            String actorId = "SYSTEM";
            try {
                actorId = utilsService.getCurrentUserData().userId();
            } catch (Exception ignored) {
            }

            String payloadStr = objectMapper.writeValueAsString(payloadObj);
            auditEventPublisher.publishMakerChecker(
                    MakerCheckerMessageInput.builder()
                            .id(UUID.randomUUID())
                            .entityName(entityName)
                            .entityPk(entityPk)
                            .payload(payloadStr)
                            .timestamp(LocalDateTime.now())
                            .maker_id(actorId)
                            .checker_id(actorId)
                            .build()
            );
        } catch (Exception e) {
            log.warn("Journalisation ClickHouse non bloquante ignorée pour {} ({}): {}", entityName, entityPk, e.getMessage());
        }
    }

    private EmployeResponse mapToEmployeResponse(EmployeEntity e) {
        return mapToEmployeResponse(e, postesOccupes.posteActuel(e.getId()).orElse(null));
    }

    private EmployeResponse mapToEmployeResponse(EmployeEntity e, PosteEntity posteActuel) {
        EmployeResponse.EmployeResponseBuilder builder = EmployeResponse.builder()
                .id(e.getId())
                .matricule(e.getMatricule())
                .nom(e.getNom())
                .prenom(e.getPrenom())
                .nomComplet(e.getPrenom() + " " + e.getNom())
                .sexe(e.getSexe())
                .dateNaissance(e.getDateNaissance())
                .lieuNaissance(e.getLieuNaissance())
                .situationMatrimoniale(e.getSituationMatrimoniale())
                .nombreEnfantsACharge(e.getNombreEnfantsACharge())
                .email(e.getEmail())
                .telephone(e.getTelephone())
                .adresse(e.getAdresse())
                .numeroCnps(e.getNumeroCnps())
                .compteBancaireRib(e.getCompteBancaireRib())
                .banqueNom(e.getBanqueNom())
                .typeContrat(e.getTypeContrat())
                .dateEmbauche(e.getDateEmbauche())
                .dateFinEssai(e.getDateFinEssai())
                .dateFinContrat(e.getDateFinContrat())
                .statutActivite(e.getStatutActivite())
                .utilisateurId(e.getUtilisateur() != null ? e.getUtilisateur().getId() : null)
                .username(e.getUtilisateur() != null ? e.getUtilisateur().getUsername() : null)
                .userId(e.getUtilisateur() != null ? e.getUtilisateur().getId().toString() : null)
                .dateCreation(e.getDateCreation());

        if (e.getUniteOrganisationnelle() != null) {
            builder.uniteId(e.getUniteOrganisationnelle().getId())
                   .uniteCode(e.getUniteOrganisationnelle().getCode())
                   .uniteIntitule(e.getUniteOrganisationnelle().getIntitule());
        }

        // Poste de l'affectation active (RG-HAB-004) : le dossier n'en garde pas de copie.
        if (posteActuel != null) {
            builder.posteId(posteActuel.getId())
                   .posteCode(posteActuel.getCodePoste())
                   .posteIntitule(posteActuel.getIntitule());
        }

        if (e.getGrilleSalariale() != null) {
            builder.grilleId(e.getGrilleSalariale().getId())
                   .categorie(e.getGrilleSalariale().getCategorie())
                   .echelon(e.getGrilleSalariale().getEchelon())
                   .groupe(e.getGrilleSalariale().getGroupe())
                   .salaireBase(e.getGrilleSalariale().getSalaireBase())
                   .tauxHoraire(e.getGrilleSalariale().getTauxHoraire());
        }

        // Contrat de travail le plus récent
        contratTravailRepository.findFirstByEmployeIdOrderByDateCreationDesc(e.getId()).ifPresent(c -> {
            builder.contratId(c.getId())
                   .numeroContrat(c.getNumeroContrat())
                   .statutContrat(c.getStatut())
                   .referenceNoteServiceDg(c.getReferenceNoteServiceDg())
                   .dateSignatureDg(c.getDateSignatureDg())
                   .signeParDg(c.getSigneParDg())
                   .workflowInstanceId(c.getWorkflowInstanceId())
                   .makerCheckerTicketId(c.getMakerCheckerTicketId());
        });

        return builder.build();
    }

    private DerogationPermissionResponse mapToDerogationResponse(DerogationPermissionEntity d) {
        return DerogationPermissionResponse.builder()
                .id(d.getId())
                .utilisateurId(d.getUtilisateur().getId())
                .username(d.getUtilisateur().getUsername())
                .nomComplet(d.getUtilisateur().getNom() + " " + d.getUtilisateur().getPrenom())
                .permission(d.getPermission())
                .dateDebut(d.getDateDebut())
                .dateFin(d.getDateFin())
                .statut(d.getStatut())
                .motif(d.getMotif())
                .referenceDecision(d.getReferenceDecision())
                .accordeParNom(d.getAccordePar() != null ? d.getAccordePar().getNom() + " " + d.getAccordePar().getPrenom() : "Direction Générale")
                .dateCreation(d.getDateCreation())
                .build();
    }

    private GrilleSalarialeResponse mapToGrilleResponse(GrilleSalarialeEntity g) {
        return GrilleSalarialeResponse.builder()
                .id(g.getId())
                .categorie(g.getCategorie())
                .echelon(g.getEchelon())
                .groupe(g.getGroupe())
                .salaireBase(g.getSalaireBase())
                .tauxHoraire(g.getTauxHoraire())
                .actif(g.getActif())
                .build();
    }

    // =========================================================================
    // GESTION DES CONTRATS ET APPROBATION FINALE DU DIRECTEUR GÉNÉRAL
    // =========================================================================

    @Transactional
    public void finaliserApprobationRecrutementDg(UUID employeId, String commentaire, UUID dgUserId) {
        finaliserApprobationRecrutementDg(employeId, commentaire, dgUserId, null);
    }

    @Transactional
    public void finaliserApprobationRecrutementDg(UUID employeId, String commentaire, UUID dgUserId, Map<String, Object> finalData) {
        if (utilsService != null && org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication() != null) {
            boolean allowed = utilsService.detientUnePermission(
                    Permissions.VALIDATE_EMPLOYE,
                    Permissions.WORKFLOW_DECISION
            );
            if (!allowed) {
                throw new AccesRefuseException("Seule l'autorité DG/DRH ou un décideur workflow habilité peut finaliser ce recrutement.");
            }
        }
        finaliserRecrutement(employeId, commentaire, dgUserId, finalData);
    }

    /** Finalisation sans contrôle de droit : l'appelant a déjà établi qui décide. */
    private void finaliserRecrutement(UUID employeId, String commentaire, UUID dgUserId, Map<String, Object> finalData) {
        log.info("Finalisation de l'approbation DG du recrutement pour l'employé: {}", employeId);

        EmployeEntity employe = employeRepository.findById(employeId).orElse(null);
        if (employe == null && finalData != null && !finalData.isEmpty()) {
            employe = creationEmploye(finalData, employeId);
        }
        if (employe == null) {
            log.warn("Employé introuvable pour la finalisation DG: {}", employeId);
            return;
        }

        ContratTravailEntity contrat = contratTravailRepository.findFirstByEmployeIdOrderByDateCreationDesc(employeId).orElse(null);
        if (contrat == null) {
            log.warn("Aucun contrat de travail trouvé pour l'employé {}", employe.getMatricule());
            return;
        }

        long seqNote = CodeSequenceService.nextOrCount(codeSequenceService, "seq_code_contrat_travail", contratTravailRepository::count);
        String refNoteService = (commentaire != null && !commentaire.isBlank())
                ? commentaire.trim()
                : String.format("NS-%d/%03d/DG/SODEPA", LocalDate.now().getYear(), seqNote);

        contrat.setStatut(StatutContrat.APPROUVE_DG);
        contrat.setSigneParDg(true);
        contrat.setDateSignatureDg(LocalDate.now());
        if (contrat.getReferenceNoteServiceDg() == null || contrat.getReferenceNoteServiceDg().isBlank() || (commentaire != null && !commentaire.isBlank())) {
            contrat.setReferenceNoteServiceDg(refNoteService);
        }
        contratTravailRepository.save(contrat);

        employe.setStatutActivite(StatutActivite.EN_FONCTION);
        employeRepository.save(employe);

        if (contrat.getMakerCheckerTicketId() != null) {
            try {
                MakerCheckerOutput checkerOutput = workflowService.findById(contrat.getMakerCheckerTicketId());
                if (checkerOutput.status() == MakerCheckerStatus.PENDING) {
                    workflowService.update(
                            contrat.getMakerCheckerTicketId(),
                            MakerCheckerStatus.ACCEPTED,
                            "Approbation définitive par le Directeur Général (Note de Service: " + refNoteService + ")",
                            dgUserId != null ? dgUserId.toString() : "DIRECTEUR_GENERAL"
                    );
                }
            } catch (Exception e) {
                log.warn("Erreur mise à jour ticket Maker-Checker lors de l'approbation DG: {}", e.getMessage());
            }
        }

        trackClickHouse(MakerCheckerEntityName.EMPLOYE.name(), employeId.toString(), Map.of(
                "action", "APPROBATION_FINALE_DG_RECRUTEMENT",
                "matricule", employe.getMatricule(),
                "numeroContrat", contrat.getNumeroContrat(),
                "referenceNoteServiceDg", refNoteService,
                "approbateurDg", dgUserId != null ? dgUserId.toString() : "DIRECTEUR_GENERAL"
        ));

        log.info("Recrutement employé {} validé par le DG avec la note de service {}", employe.getMatricule(), refNoteService);
    }

    private void enrichirEmployeAvecWorkflow(EmployeResponse res, WorkflowInstanceEntity wf) {
        if (res == null || wf == null) {
            return;
        }
        res.setEnCoursDeModification(true);
        res.setWorkflowEnCours(true);
        res.setWorkflowInstanceId(wf.getId());
        res.setWorkflowStatut(wf.getStatut() != null ? wf.getStatut().name() : null);
        WorkflowCurrentDataResponse current = workflowStateService.getCachedCurrentData(wf);
        res.setWorkflowOperationType(current.getOperationType() != null ? current.getOperationType() : "UPDATE");
        if (current.getAttachments() != null && !current.getAttachments().isEmpty()) {
            res.setPiecesJointesWorkflow(current.getAttachments());
        }
    }

    private EmployeResponse buildDraftEmployeFromWorkflow(
            UUID employeId,
            WorkflowInstanceEntity wf,
            Map<String, Object> data,
            WorkflowCurrentDataResponse current
    ) {
        CreerEmployeRequest req = convertPayloadSafe(data, CreerEmployeRequest.class);
        String nom = req.getNom() != null ? req.getNom().trim() : asString(data.get("nom"));
        String prenom = req.getPrenom() != null ? req.getPrenom().trim() : asString(data.get("prenom"));
        UUID uniteId = req.getUniteOrganisationnelleId() != null ? req.getUniteOrganisationnelleId() : parseUuidSafe(asString(data.get("uniteOrganisationnelleId")));
        UUID ticketId = parseUuidSafe(asString(data.get("makerCheckerRequestId")));

        return EmployeResponse.builder()
                .id(employeId)
                .matricule(asString(data.get("matricule")))
                .nom(nom)
                .prenom(prenom)
                .nomComplet(((prenom != null ? prenom : "") + " " + (nom != null ? nom : "")).trim())
                .sexe(req.getSexe())
                .dateNaissance(req.getDateNaissance())
                .lieuNaissance(req.getLieuNaissance())
                .situationMatrimoniale(req.getSituationMatrimoniale())
                .nombreEnfantsACharge(req.getNombreEnfantsACharge())
                .email(req.getEmail())
                .telephone(req.getTelephone())
                .adresse(req.getAdresse())
                .numeroCnps(req.getNumeroCnps())
                .compteBancaireRib(req.getCompteBancaireRib())
                .banqueNom(req.getBanqueNom())
                .typeContrat(req.getTypeContrat() != null ? req.getTypeContrat() : TypeContrat.CDI)
                .dateEmbauche(req.getDateEmbauche())
                .dateFinEssai(req.getDateFinEssai())
                .dateFinContrat(req.getDateFinContrat())
                .statutActivite(StatutActivite.EN_FONCTION)
                .contratId(parseUuidSafe(asString(data.get("contratId"))))
                .numeroContrat(asString(data.get("numeroContrat")))
                .statutContrat(StatutContrat.EN_ATTENTE_VALIDATION)
                .signeParDg(false)
                .workflowInstanceId(wf != null ? wf.getId() : null)
                .makerCheckerTicketId(ticketId)
                .uniteId(uniteId)
                .uniteCode(asString(data.get("uniteCode")))
                .uniteIntitule(asString(data.get("uniteIntitule")))
                .grilleId(parseUuidSafe(asString(data.get("grilleSalarialeId"))))
                .categorie(req.getCategorie())
                .echelon(req.getEchelon())
                .salaireBase(asBigDecimal(data.get("salaireBase")))
                .tauxHoraire(asBigDecimal(data.get("tauxHoraire")))
                .dateCreation(wf != null && wf.getDateInitiation() != null
                        ? LocalDateTime.ofInstant(wf.getDateInitiation(), java.time.ZoneId.systemDefault())
                        : LocalDateTime.now())
                .enCoursDeModification(true)
                .workflowEnCours(wf != null)
                .workflowStatut(wf != null && wf.getStatut() != null ? wf.getStatut().name() : "EN_COURS")
                .workflowOperationType(current != null && current.getOperationType() != null ? current.getOperationType() : "CREATE")
                .piecesJointesWorkflow(current != null ? current.getAttachments() : new java.util.ArrayList<>())
                .build();
    }

    private boolean matchesEmployeSearch(String nom, String prenom, String matricule, String recherche) {
        if (recherche == null || recherche.isBlank()) {
            return true;
        }
        String q = recherche.toLowerCase().trim();
        return (nom != null && nom.toLowerCase().contains(q))
                || (prenom != null && prenom.toLowerCase().contains(q))
                || (matricule != null && matricule.toLowerCase().contains(q));
    }

    private String asString(Object val) {
        return val != null ? val.toString() : null;
    }

    private UUID parseUuidSafe(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private java.math.BigDecimal asBigDecimal(Object val) {
        if (val == null) {
            return null;
        }
        if (val instanceof java.math.BigDecimal bd) {
            return bd;
        }
        try {
            return new java.math.BigDecimal(val.toString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Transactional
    public ContratTravailResponse approuverContratDg(UUID contratId, ApprobationContratDgRequest req) {
        utilsService.hasPermission(Permissions.VALIDATE_EMPLOYE);
        // Le contrat s'approuve au terme du circuit de recrutement, jamais à côté.
        com.sodepa.erp.workflow.application.DecisionDuMoteur.exiger();

        ContratTravailEntity contrat = contratTravailRepository.findById(contratId)
                .orElseThrow(() -> new IllegalArgumentException("Contrat introuvable avec l'ID: " + contratId));

        contrat.setStatut(StatutContrat.APPROUVE_DG);
        contrat.setSigneParDg(true);
        contrat.setDateSignatureDg(req.getDateSignature() != null ? req.getDateSignature() : LocalDate.now());
        contrat.setReferenceNoteServiceDg(req.getReferenceNoteServiceDg());
        contrat = contratTravailRepository.save(contrat);

        EmployeEntity employe = contrat.getEmploye();
        if (employe != null) {
            employe.setStatutActivite(StatutActivite.EN_FONCTION);
            employeRepository.save(employe);
        }

        if (contrat.getMakerCheckerTicketId() != null) {
            try {
                workflowService.update(
                        contrat.getMakerCheckerTicketId(),
                        MakerCheckerStatus.ACCEPTED,
                        "Approbation formelle DG : " + req.getReferenceNoteServiceDg(),
                        utilsService.getCurrentUserData().userId()
                );
            } catch (Exception e) {
                log.warn("Erreur Maker-Checker lors de l'approbation contrat {}: {}", contratId, e.getMessage());
            }
        }

        trackClickHouse("CONTRAT_TRAVAIL", contratId.toString(), Map.of(
                "action", "APPROBATION_MANUELLE_DG_CONTRAT",
                "numeroContrat", contrat.getNumeroContrat(),
                "referenceNoteServiceDg", req.getReferenceNoteServiceDg()
        ));

        return mapToContratResponse(contrat);
    }

    @Transactional(readOnly = true)
    public List<ContratTravailResponse> listerContrats(UUID employeId, StatutContrat statut) {
        utilsService.hasPermission(Permissions.LIST_EMPLOYE);
        List<ContratTravailEntity> baseList;
        if (employeId != null) {
            baseList = contratTravailRepository.findByEmployeId(employeId);
        } else if (statut != null) {
            baseList = contratTravailRepository.findByStatut(statut);
        } else {
            baseList = contratTravailRepository.findAll();
        }
        return baseList.stream()
                .filter(c -> statut == null || c.getStatut() == statut)
                .map(this::mapToContratResponse)
                // Le salaire ne se lit que dans le contrat lui-même (VIEW_EMPLOYE).
                .peek(c -> c.setSalaireBase(null))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public ContratTravailResponse getContratById(UUID id) {
        utilsService.hasPermission(Permissions.VIEW_EMPLOYE);
        ContratTravailEntity contrat = contratTravailRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Contrat introuvable avec l'ID: " + id));
        return mapToContratResponse(contrat);
    }

    public ContratTravailResponse mapToContratResponse(ContratTravailEntity c) {
        return ContratTravailResponse.builder()
                .id(c.getId())
                .numeroContrat(c.getNumeroContrat())
                .employeId(c.getEmploye() != null ? c.getEmploye().getId() : null)
                .employeMatricule(c.getEmploye() != null ? c.getEmploye().getMatricule() : null)
                .employeNomComplet(c.getEmploye() != null ? c.getEmploye().getPrenom() + " " + c.getEmploye().getNom() : null)
                .typeContrat(c.getTypeContrat())
                .statut(c.getStatut())
                .dateDebut(c.getDateDebut())
                .dateFinEssai(c.getDateFinEssai())
                .dateFinContrat(c.getDateFinContrat())
                .categorie(c.getCategorie())
                .echelon(c.getEchelon())
                .salaireBase(c.getSalaireBase())
                .referenceNoteServiceDg(c.getReferenceNoteServiceDg())
                .dateSignatureDg(c.getDateSignatureDg())
                .signeParDg(c.getSigneParDg())
                .workflowInstanceId(c.getWorkflowInstanceId())
                .makerCheckerTicketId(c.getMakerCheckerTicketId())
                .uniteId(c.getUniteOrganisationnelle() != null ? c.getUniteOrganisationnelle().getId() : null)
                .uniteIntitule(c.getUniteOrganisationnelle() != null ? c.getUniteOrganisationnelle().getIntitule() : null)
                .posteId(c.getPoste() != null ? c.getPoste().getId() : null)
                .posteIntitule(c.getPoste() != null ? c.getPoste().getIntitule() : null)
                .dateCreation(c.getDateCreation())
                .build();
    }
}
