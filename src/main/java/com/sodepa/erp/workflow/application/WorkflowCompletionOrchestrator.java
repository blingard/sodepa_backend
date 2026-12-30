package com.sodepa.erp.workflow.application;

import com.sodepa.erp.achats.application.AchatsService;
import com.sodepa.erp.authorisation.application.ProfilsSousControle;
import com.sodepa.erp.budgetaire.commun.DeciderDemandeInput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.PointControleAdapter;
import com.sodepa.erp.budgetaire.exercice.application.inputs.DeciderDemandeExerciceInput;
import com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.ExerciceBudgetaireAdapter;
import com.sodepa.erp.budgetaire.importation.infrastructure.adapter.ImportBudgetAdapter;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.budgetaire.nature.infrastructure.adapter.NatureBudgetaireAdapter;
import com.sodepa.erp.budgetaire.nomenclature.application.inputs.DeciderDemandeNomenclatureInput;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.adapter.NomenclatureAdapter;
import com.sodepa.erp.budgetaire.parametre.infrastructure.adapter.ParametreBudgetaireAdapter;
import com.sodepa.erp.budgetaire.plan.infrastructure.adapter.PlanCodificationAdapter;
import com.sodepa.erp.budgetaire.source.infrastructure.adapter.SourceFinancementAdapter;
import com.sodepa.erp.budgetaire.structure.application.inputs.DeciderDemandeStructureInput;
import com.sodepa.erp.budgetaire.structure.infrastructure.adapter.StructureBudgetaireAdapter;
import com.sodepa.erp.comptabilite.generale.application.inputs.ValidateOrRejectSubmissionInput;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.*;
import com.sodepa.erp.formation.application.FormationService;
import com.sodepa.erp.ged.core.application.GedLifecycleService;
import com.sodepa.erp.organigramme.infrastructure.adapter.OrganigrammeAdapter;
import com.sodepa.erp.paie.application.PaieService;
import com.sodepa.erp.pastoral.application.CheptelService;
import com.sodepa.erp.rh.application.RhService;
import com.sodepa.erp.share.CurrentUserAuthenticationToken;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.tresorerie.regies.application.RegiesTresorerieService;
import com.sodepa.erp.user.infrastructure.adapter.UserAdapter;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.utils.UserManagementEnginePort;
import com.sodepa.erp.utils.UserOutput;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.event.EventListener;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Orchestrateur central unifié exécutant automatiquement la validation ou le rejet
 * final des entités métiers dès qu'une instance du moteur de workflow SODEPA
 * arrive à son terme (APPROUVE ou REJETE).
 */
@Component
@Slf4j
public class WorkflowCompletionOrchestrator {

    @Autowired
    private MakerCheckerRequestJpaRepo makerCheckerRepo;

    @Autowired(required = false)
    @Lazy
    private UserManagementEnginePort userManagementEnginePort;

    @Autowired @Lazy private AchatsService achatsService;
    @Autowired @Lazy private ExerciceBudgetaireAdapter exerciceBudgetaireAdapter;
    @Autowired @Lazy private NomenclatureAdapter nomenclatureAdapter;
    @Autowired @Lazy private StructureBudgetaireAdapter structureBudgetaireAdapter;
    @Autowired @Lazy private NatureBudgetaireAdapter natureBudgetaireAdapter;
    @Autowired @Lazy private SourceFinancementAdapter sourceFinancementAdapter;
    @Autowired @Lazy private PointControleAdapter pointControleAdapter;
    @Autowired @Lazy private ParametreBudgetaireAdapter parametreBudgetaireAdapter;
    @Autowired @Lazy private LigneBudgetaireAdapter ligneBudgetaireAdapter;
    @Autowired @Lazy private PlanCodificationAdapter planCodificationAdapter;
    @Autowired @Lazy private ImportBudgetAdapter importBudgetAdapter;
    @Autowired @Lazy private BankAdapter bankAdapter;
    @Autowired @Lazy private CompteAdapter compteAdapter;
    @Autowired @Lazy private ImmobilisationAdapter immobilisationAdapter;
    @Autowired @Lazy private JournalAdapter journalAdapter;
    @Autowired @Lazy private TiersAdapter tiersAdapter;
    @Autowired @Lazy private EcritureAdapter ecritureAdapter;
    @Autowired @Lazy private com.sodepa.erp.workflow.application.operations.CatalogueOperations catalogueOperations;
    @Autowired @Lazy private com.sodepa.erp.comptabilite.generale.infrastructure.adapter.FiscalYearClosingAdapter fiscalYearClosingAdapter;
    @Autowired @Lazy private OrganigrammeAdapter organigrammeAdapter;
    @Autowired @Lazy private PaieService paieService;
    @Autowired @Lazy private CheptelService cheptelService;
    @Autowired @Lazy private RhService rhService;
    @Autowired @Lazy private RegiesTresorerieService regiesTresorerieService;
    @Autowired @Lazy private FormationService formationService;
    @Autowired @Lazy private UserAdapter userAdapter;
    @Autowired @Lazy private ProfilsSousControle profilsSousControle;

    @Autowired(required = false)
    @Lazy
    private GedLifecycleService gedLifecycleService;

    /**
     * Écoute la complétion finale d'une instance de workflow (toutes les étapes actives validées)
     * et applique immédiatement la décision en base de données.
     */
    @EventListener
    @Transactional
    public void onWorkflowCompleted(WorkflowInstanceCompletedEvent event) {
        log.info("Orchestrateur Workflow [APPROUVE] : instance={} entite={}/{} validateurFinal={}",
                event.instanceId(), event.entityName(), event.entityId(), event.dernierActeurId());

        // 1. Cas des processus hors MakerChecker (Formation, documents GED)
        if (handleDirectDomainCompletion(event.instanceId(), event.entityName(), event.entityId(), true, event.dernierActeurId(), "Validé via le circuit de workflow")) {
            return;
        }

        // 2. Cas des 33 entités MakerChecker
        Optional<MakerCheckerRequestEntity> reqOpt = resolveMakerCheckerRequest(event.instanceId());

        if (reqOpt.isEmpty()) {
            log.debug("Aucune requête MakerChecker PENDING associée à l'entité {}/{} (instance {})",
                    event.entityName(), event.entityId(), event.instanceId());
            return;
        }

        MakerCheckerRequestEntity req = reqOpt.get();
        if (req.getStatus() != MakerCheckerStatus.PENDING) {
            return;
        }

        // Une opération s'exécute telle qu'elle a été demandée : ses arguments ne se retouchent pas en chemin.
        if (req.getEntityName() != MakerCheckerEntityName.OPERATION
                && event.finalData() != null && !event.finalData().isEmpty()) {
            java.util.Map<String, Object> consolidated = new java.util.LinkedHashMap<>();
            if (req.getPayload() != null) {
                consolidated.putAll(req.getPayload());
            }
            consolidated.putAll(event.finalData());
            req.setPayload(consolidated);
        }
        executeMakerCheckerDecision(
                req,
                MakerCheckerStatus.ACCEPTED,
                "Approuvé à l'issue du circuit de validation (" + event.workflowCode() + ")",
                event.dernierActeurId()
        );
    }

    /**
     * Écoute le rejet d'une instance de workflow par un validateur obligatoire
     * et rejette immédiatement la requête métier associée.
     */
    @EventListener
    @Transactional
    public void onWorkflowRejected(WorkflowInstanceRejectedEvent event) {
        log.info("Orchestrateur Workflow [REJETE] : instance={} entite={}/{} par={} motif={}",
                event.instanceId(), event.entityName(), event.entityId(), event.acteurRejetId(), event.motifRejet());

        String motif = (event.motifRejet() != null && !event.motifRejet().isBlank())
                ? event.motifRejet()
                : "Rejeté lors du circuit de validation (" + event.workflowCode() + ")";

        if (handleDirectDomainCompletion(event.instanceId(), event.entityName(), event.entityId(), false, event.acteurRejetId(), motif)) {
            return;
        }

        Optional<MakerCheckerRequestEntity> reqOpt = resolveMakerCheckerRequest(event.instanceId());

        if (reqOpt.isEmpty()) {
            return;
        }

        MakerCheckerRequestEntity req = reqOpt.get();
        if (req.getStatus() != MakerCheckerStatus.PENDING) {
            return;
        }

        executeMakerCheckerDecision(req, MakerCheckerStatus.REJECTED, motif, event.acteurRejetId());
    }

    /**
     * La demande que ce circuit porte, et elle seule. Chercher à défaut une
     * demande en attente sur le même objet laisserait un circuit lancé par un
     * autre trancher une demande qui n'est pas la sienne.
     */
    private Optional<MakerCheckerRequestEntity> resolveMakerCheckerRequest(UUID workflowInstanceId) {
        return workflowInstanceId == null ? Optional.empty()
                : makerCheckerRepo.findByWorkflowInstanceId(workflowInstanceId)
                        .filter(d -> d.getStatus() == MakerCheckerStatus.PENDING);
    }

    /**
     * Exécute la décision finale sur une requête MakerChecker sous l'identité réelle
     * du valideur (avec ses permissions effectives en base) et en appliquant strictement
     * la règle Maker != Checker.
     *
     * <p>Un rejet clôt le circuit dès l'étape où il est prononcé. Or une étape intermédiaire
     * se confie souvent à un poste qui n'a pas le droit de décider l'objet : la personne
     * pouvait approuver, pas rejeter (#281). Le moteur a déjà vérifié que la tâche était la
     * sienne ; il lui prête donc, le temps du rejet, les droits de décision de cet objet.
     * L'acceptation, qui écrit l'objet, exige toujours les droits propres du valideur.</p>
     */
    @Transactional
    public void executeMakerCheckerDecision(
            MakerCheckerRequestEntity req,
            MakerCheckerStatus decision,
            String notes,
            UUID decideParId) {

        if (decideParId == null) {
            throw new AccesRefuseException(
                    "Impossible de finaliser la décision métier sans valideur identifié.");
        }
        if (req.getMakerId() != null && decideParId.toString().equals(req.getMakerId())) {
            throw new AccesRefuseException(
                    "Séparation des tâches (Maker-Checker) : l'auteur de la demande ne peut pas la valider.");
        }

        ValidateOrRejectSubmissionInput input = new ValidateOrRejectSubmissionInput(
                req.getId(),
                decision,
                notes,
                req.getCheckerOperationType()
        );

        // Aucune erreur n'est avalée : l'écouteur est synchrone, une décision
        // refusée par l'adaptateur (droit, règle métier, conflit) annule toute la
        // transaction de la tâche et revient à celui qui décide. Avalée, elle
        // laissait la demande en attente alors que le circuit se disait clos.
        java.util.Set<Permissions> droitsSysteme = (req.getEntityName() == MakerCheckerEntityName.OPERATION
                ? catalogueOperations.decisionPour(req.getPayload())
                : PermissionsDeDecision.pour(req.getEntityName()))
                .map(java.util.Set::of).orElse(java.util.Set.of());
        java.util.Set<Permissions> droitsPretes = decision == MakerCheckerStatus.REJECTED
                ? PermissionsDeDecision.pourRejeter(req.getEntityName()) : java.util.Set.of();
        runAsValidator(decideParId, droitsSysteme, droitsPretes, () -> {
            switch (req.getEntityName()) {
                case OPERATION -> deciderOperation(req, decision, notes, decideParId);
                case BANQUE -> bankAdapter.validateOrReject(input);
                // La clôture annuelle s'exécute à l'acceptation ; sans ce cas, elle était
                // marquée acceptée sans qu'aucune écriture de clôture soit passée.
                case FISCALYEARCLOSING -> fiscalYearClosingAdapter.generateFiscalYearClosingSimulation(input);
                case TIERS -> tiersAdapter.validateOrReject(input);
                case COMPTE -> compteAdapter.validateOrReject(input);
                case IMMOBILISATION -> immobilisationAdapter.validateOrReject(input);
                case JOURNAL -> journalAdapter.validateOrReject(input);
                case ECRITURE -> ecritureAdapter.validateOrReject(input);
                case USER -> userAdapter.validateOrReject(input);
                case FOURNISSEUR -> achatsService.validateOrRejectFournisseur(input);
                case EXPRESSION_BESOIN -> achatsService.validateOrRejectExpressionBesoin(input);
                case MARCHE_DOSSIER -> achatsService.validateOrRejectMarcheDossier(input);
                case MARCHE_RECEPTION_PV -> achatsService.validateOrRejectPvReception(input);
                case LIQUIDATION_FACTURE -> achatsService.validateOrRejectLiquidationFacture(input);
                // Exercice budgétaire (US-BUD-101) : sans ce cas, la branche par défaut
                // marquait la demande acceptée sans créer l'exercice.
                case BUDGET_EXERCICE -> exerciceBudgetaireAdapter.decider(
                        new DeciderDemandeExerciceInput(req.getId(), decision, notes));
                case BUDGET_NOMENCLATURE -> nomenclatureAdapter.decider(
                        new DeciderDemandeNomenclatureInput(req.getId(), decision, notes));
                case BUDGET_STRUCTURE -> structureBudgetaireAdapter.decider(
                        new DeciderDemandeStructureInput(req.getId(), decision, notes));
                case BUDGET_NATURE -> natureBudgetaireAdapter.decider(
                        new DeciderDemandeInput(req.getId(), decision, notes));
                case BUDGET_POINT_CONTROLE -> pointControleAdapter.decider(
                        new DeciderDemandeInput(req.getId(), decision, notes));
                case BUDGET_SOURCE_FINANCEMENT -> sourceFinancementAdapter.decider(
                        new DeciderDemandeInput(req.getId(), decision, notes));
                case BUDGET_PARAMETRE -> parametreBudgetaireAdapter.decider(
                        new DeciderDemandeInput(req.getId(), decision, notes));
                case BUDGET_LIGNE -> ligneBudgetaireAdapter.decider(
                        new DeciderDemandeInput(req.getId(), decision, notes));
                case BUDGET_PLAN_CODIFICATION -> planCodificationAdapter.decider(
                        new DeciderDemandeInput(req.getId(), decision, notes));
                case BUDGET_IMPORT -> importBudgetAdapter.decider(
                        new DeciderDemandeInput(req.getId(), decision, notes));
                case UNITE_ORGANISATIONNELLE -> organigrammeAdapter.validateOrRejectUnite(input);
                case POSTE -> organigrammeAdapter.validateOrRejectPoste(input);
                case AFFECTATION_POSTE -> organigrammeAdapter.validateOrRejectAffectation(input);
                case DELEGATION_SIGNATURE -> organigrammeAdapter.validateOrRejectDelegation(input);
                case PAIE_PERIODE -> paieService.validateOrRejectPeriodePaie(input);
                case PAIE_VARIABLE -> paieService.validateOrRejectVariablePaie(input);
                case BOVIN_NAISSANCE, BOVIN_MOUVEMENT, BOVIN_SORTIE -> cheptelService.validateOrRejectBovin(input);
                case HERD_COMPOSITION -> cheptelService.validateOrRejectHerdComposition(input);
                case EMPLOYE -> rhService.validateOrRejectEmploye(input);
                case DEROGATION_PERMISSION -> rhService.validateOrRejectDerogation(input);
                // L'acceptation crée l'approvisionnement en attente du DAF ; les
                // signatures DAF puis DG passent par leurs routes, par deux personnes.
                case REGIE_APPROVISIONNEMENT -> regiesTresorerieService.validateOrRejectApprovisionnement(input);
                case REGIE_DEPENSE -> regiesTresorerieService.validateOrRejectDepense(input);
                case PROFIL_COMPTE -> profilsSousControle.deciderProfilCompte(req.getId(), decision, notes);
                case PROFIL_POSTE -> profilsSousControle.deciderProfilPoste(req.getId(), decision, notes);
                case PROFIL_FONCTIONNEL -> profilsSousControle.deciderProfilFonctionnel(req.getId(), decision, notes);
                case REGLE_SOD -> profilsSousControle.deciderRegleSod(req.getId(), decision, notes);
                // Le mot de passe se remet à celui qui décide, sur l'écran des comptes : clos ici, la demande
                // passerait « acceptée » sans que personne ne reçoive le mot de passe (#224).
                case MOT_DE_PASSE_PROVISOIRE -> throw new com.sodepa.erp.share.erreurs.ConflitMetierException(
                        "DECISION_PAR_ECRAN_COMPTES",
                        "La remise d'un mot de passe provisoire se tranche depuis l'écran des comptes, "
                                + "où le mot de passe est remis.");
                default -> {
                    req.setStatus(decision);
                    req.setNotes(notes);
                    req.setCheckerId(decideParId.toString());
                    req.setDecidedAt(java.time.Instant.now());
                    makerCheckerRepo.save(req);
                }
            }
        });
    }

    /**
     * Opération sous circuit : le valideur final doit en avoir le droit de
     * décision ; acceptée, elle s'exécute au nom de son auteur, avec les droits
     * qu'il avait pour la demander. Un rejet n'exécute rien : il reste possible
     * même quand l'opération a disparu du catalogue.
     */
    private void deciderOperation(MakerCheckerRequestEntity req, MakerCheckerStatus decision, String notes, UUID decideParId) {
        if (decision == MakerCheckerStatus.ACCEPTED) {
            Permissions droit = catalogueOperations.decisionPour(req.getPayload())
                    .orElseThrow(() -> new com.sodepa.erp.share.erreurs.ConflitMetierException("OPERATION_INCONNUE",
                            "Cette opération n'existe plus : la demande ne peut qu'être rejetée."));
            boolean habilite = SecurityContextHolder.getContext().getAuthentication() instanceof CurrentUserAuthenticationToken t
                    && t.getUserData().map(UserData::permissions).filter(p -> p != null && p.contains(droit)).isPresent();
            if (!habilite) {
                throw new AccesRefuseException("La validation finale de cette opération exige la permission " + droit.name() + ".");
            }
            executerEnValideur(UUID.fromString(req.getMakerId()), () -> catalogueOperations.executer(req));
        }
        req.setStatus(decision);
        req.setNotes(notes);
        req.setCheckerId(decideParId.toString());
        req.setDecidedAt(java.time.Instant.now());
        makerCheckerRepo.save(req);
    }

    private boolean handleDirectDomainCompletion(
            UUID instanceId,
            String entityName,
            String entityId,
            boolean approved,
            UUID decideParId,
            String motif) {
        if (entityName == null || entityId == null) {
            return false;
        }
        UUID id;
        try {
            id = UUID.fromString(entityId);
        } catch (IllegalArgumentException e) {
            return false;
        }

        return switch (entityName) {
            // Un circuit n'appose qu'un visa, celui qui manque, sous l'identité de son
            // dernier valideur : SDRH, DAF et DG restent trois personnes distinctes.
            case "FORMATION_PLAN" -> {
                if (approved) {
                    runAsValidator(decideParId, () -> formationService.apposerVisaSuivant(id));
                }
                yield true;
            }
            case "STAGE_RALLONGE" -> {
                // Un refus peut venir d'une étape intermédiaire, tenue par une autre personne que le DG.
                runAsValidator(decideParId, Set.of(),
                        approved ? Set.of() : Set.of(Permissions.ACCORDER_RALLONGE_STAGE_DG),
                        () -> formationService.validerRallonge(id, approved, null));
                yield true;
            }
            case "FORMATION_RECLASSEMENT" -> {
                if (approved) {
                    runAsValidator(decideParId, () ->
                            formationService.validerReclassementDg(id)
                    );
                }
                yield true;
            }
            case "DOCUMENT_GED" -> {
                if (gedLifecycleService == null) {
                    log.debug("GedLifecycleService absent du contexte : finalisation DOCUMENT_GED ignorée pour {}", id);
                    yield true;
                }
                runAsValidator(decideParId, () -> gedLifecycleService.onWorkflowDecision(id, instanceId, approved, motif, null));
                yield true;
            }
            default -> false;
        };
    }

    /**
     * Exécute la finalisation métier sous l'identité réelle du valideur et ses permissions
     * effectives en base (aucune élévation de privilèges, aucun ROLE_ADMIN).
     */
    private void runAsValidator(UUID validatorUserId, Runnable action) {
        runAsValidator(validatorUserId, Set.of(), Set.of(), action);
    }

    /**
     * @param droitsSysteme droits du système quand il est le valideur final
     *                      ({@link DecisionDuMoteur#SYSTEME}) : ceux de décider cet objet, rien d'autre
     * @param droitsPretes  droits ajoutés à ceux de la personne le temps de l'action (rejet seulement)
     */
    private void runAsValidator(UUID validatorUserId, Set<Permissions> droitsSysteme, Set<Permissions> droitsPretes,
                                Runnable action) {
        if (validatorUserId == null) {
            throw new AccesRefuseException(
                    "Aucun valideur identifié pour appliquer la décision de workflow.");
        }
        Runnable decision = () -> DecisionDuMoteur.pendant(action);
        if (DecisionDuMoteur.SYSTEME.equals(validatorUserId)) {
            executerEnSysteme(droitsSysteme, decision);
            return;
        }
        executerEnValideur(validatorUserId, droitsPretes, decision);
    }

    private void executerEnSysteme(Set<Permissions> droits, Runnable action) {
        if (droits.isEmpty()) {
            throw new AccesRefuseException("Le système ne peut pas appliquer seul la décision sur cet objet.");
        }
        Set<Permissions> permissions = java.util.EnumSet.copyOf(droits);
        permissions.add(Permissions.WORKFLOW_DECISION);
        UserData systeme = UserData.builder()
                .userId(DecisionDuMoteur.SYSTEME.toString())
                .username("systeme")
                .name("Système (validation automatique)")
                .permissions(permissions)
                .phoneNumbers(Collections.emptySet())
                .posteData(Collections.emptySet())
                .isAdmin(false)
                .build();
        Authentication previousAuth = SecurityContextHolder.getContext().getAuthentication();
        try {
            SecurityContextHolder.getContext().setAuthentication(new CurrentUserAuthenticationToken(
                    "systeme", "N/A", permissions.stream().map(p -> new SimpleGrantedAuthority(p.name())).toList(), systeme));
            action.run();
        } finally {
            SecurityContextHolder.getContext().setAuthentication(previousAuth);
        }
    }

    private void executerEnValideur(UUID validatorUserId, Runnable action) {
        executerEnValideur(validatorUserId, Set.of(), action);
    }

    private void executerEnValideur(UUID validatorUserId, Set<Permissions> droitsPretes, Runnable action) {

        Authentication previousAuth = SecurityContextHolder.getContext().getAuthentication();
        if (previousAuth instanceof CurrentUserAuthenticationToken currentToken) {
            boolean sameUser = currentToken.getUserData()
                    .map(UserData::userId)
                    .filter(uid -> validatorUserId.toString().equals(uid))
                    .isPresent();
            if (sameUser) {
                executerAvec(currentToken, droitsPretes, action);
                return;
            }
        }

        if (userManagementEnginePort == null) {
            throw new AccesRefuseException(
                    "Impossible de résoudre les habilitations réelles du valideur " + validatorUserId + ".");
        }

        UserManagementEnginePort.AuthContext authContext = userManagementEnginePort.resolveAuthContext(validatorUserId);
        if (authContext == null || authContext.user() == null) {
            throw new AccesRefuseException(
                    "Compte valideur introuvable ou inactif : " + validatorUserId);
        }

        UserOutput user = authContext.user();
        if (!user.actif()) {
            throw new AccesRefuseException(
                    "Compte valideur inactif : " + validatorUserId);
        }
        Set<Permissions> effectivePermissions = user.permissions() != null
                ? user.permissions()
                : Collections.emptySet();
        String fullName = ((user.prenom() != null ? user.prenom() : "")
                + " " + (user.nom() != null ? user.nom() : "")).trim();
        if (fullName.isBlank()) {
            fullName = user.username();
        }
        Set<com.sodepa.erp.share.PosteData> posteData = authContext.activePostes() != null
                ? authContext.activePostes().stream()
                        .map(com.sodepa.erp.share.PosteData::fromDto)
                        .collect(java.util.stream.Collectors.toSet())
                : Collections.emptySet();

        UserData validatorUserData = UserData.builder()
                .userId(user.id() != null ? user.id().toString() : validatorUserId.toString())
                .username(user.username())
                .name(fullName)
                .email(user.email())
                .permissions(effectivePermissions)
                .phoneNumbers(user.telephones() != null ? user.telephones() : Collections.emptySet())
                .posteData(posteData)
                .isAdmin(false)
                .build();

        List<SimpleGrantedAuthority> authorities = effectivePermissions.stream()
                .map(p -> new SimpleGrantedAuthority(p.name()))
                .toList();

        CurrentUserAuthenticationToken validatorToken = new CurrentUserAuthenticationToken(
                user.username(),
                "N/A",
                authorities,
                validatorUserData
        );

        try {
            SecurityContextHolder.getContext().setAuthentication(validatorToken);
            executerAvec(validatorToken, droitsPretes, action);
        } finally {
            SecurityContextHolder.getContext().setAuthentication(previousAuth);
        }
    }

    /** Exécute l'action sous ce jeton, augmenté des droits prêtés ; la session d'origine est rendue ensuite. */
    private void executerAvec(CurrentUserAuthenticationToken jeton, Set<Permissions> droitsPretes, Runnable action) {
        UserData personne = jeton.getUserData().orElse(null);
        Set<Permissions> propres = personne == null || personne.permissions() == null ? Set.of() : personne.permissions();
        if (personne == null || propres.containsAll(droitsPretes)) {
            action.run();
            return;
        }
        Set<Permissions> permissions = java.util.EnumSet.copyOf(droitsPretes);
        permissions.addAll(propres);
        UserData augmentee = new UserData(personne.username(), personne.name(), personne.userId(), personne.phoneNumbers(),
                personne.email(), permissions, personne.sessionId(), personne.jwtToken(), personne.iamId(),
                personne.posteData(), personne.isAdmin());
        Authentication origine = SecurityContextHolder.getContext().getAuthentication();
        try {
            SecurityContextHolder.getContext().setAuthentication(new CurrentUserAuthenticationToken(
                    personne.username(), "N/A",
                    permissions.stream().map(p -> new SimpleGrantedAuthority(p.name())).toList(), augmentee));
            action.run();
        } finally {
            SecurityContextHolder.getContext().setAuthentication(origine);
        }
    }
}
