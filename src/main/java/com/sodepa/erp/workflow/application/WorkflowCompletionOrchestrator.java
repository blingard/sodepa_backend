package com.sodepa.erp.workflow.application;

import com.sodepa.erp.authorisation.application.ProfilsSousControle;
import com.sodepa.erp.achats.application.AchatsService;
import com.sodepa.erp.budgetaire.commun.DeciderDemandeInput;
import com.sodepa.erp.budgetaire.exercice.application.inputs.DeciderDemandeExerciceInput;
import com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.ExerciceBudgetaireAdapter;
import com.sodepa.erp.budgetaire.nomenclature.application.inputs.DeciderDemandeNomenclatureInput;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.budgetaire.nature.infrastructure.adapter.NatureBudgetaireAdapter;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.adapter.NomenclatureAdapter;
import com.sodepa.erp.budgetaire.source.infrastructure.adapter.SourceFinancementAdapter;
import com.sodepa.erp.budgetaire.parametre.infrastructure.adapter.ParametreBudgetaireAdapter;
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
    @Autowired @Lazy private ParametreBudgetaireAdapter parametreBudgetaireAdapter;
    @Autowired @Lazy private LigneBudgetaireAdapter ligneBudgetaireAdapter;
    @Autowired @Lazy private BankAdapter bankAdapter;
    @Autowired @Lazy private CompteAdapter compteAdapter;
    @Autowired @Lazy private ImmobilisationAdapter immobilisationAdapter;
    @Autowired @Lazy private JournalAdapter journalAdapter;
    @Autowired @Lazy private TiersAdapter tiersAdapter;
    @Autowired @Lazy private EcritureAdapter ecritureAdapter;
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

        // 1. Cas des processus hors MakerChecker (Formation, Écriture comptable, Pré-engagement)
        if (handleDirectDomainCompletion(event.entityName(), event.entityId(), true, event.dernierActeurId(), "Validé via le circuit de workflow")) {
            return;
        }

        // 2. Cas des 33 entités MakerChecker
        Optional<MakerCheckerRequestEntity> reqOpt = resolveMakerCheckerRequest(
                event.instanceId(), event.entityName(), event.entityId());

        if (reqOpt.isEmpty()) {
            log.debug("Aucune requête MakerChecker PENDING associée à l'entité {}/{} (instance {})",
                    event.entityName(), event.entityId(), event.instanceId());
            return;
        }

        MakerCheckerRequestEntity req = reqOpt.get();
        if (req.getStatus() != MakerCheckerStatus.PENDING) {
            return;
        }

        if (event.finalData() != null && !event.finalData().isEmpty()) {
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

        if (handleDirectDomainCompletion(event.entityName(), event.entityId(), false, event.acteurRejetId(), motif)) {
            return;
        }

        Optional<MakerCheckerRequestEntity> reqOpt = resolveMakerCheckerRequest(
                event.instanceId(), event.entityName(), event.entityId());

        if (reqOpt.isEmpty()) {
            return;
        }

        MakerCheckerRequestEntity req = reqOpt.get();
        if (req.getStatus() != MakerCheckerStatus.PENDING) {
            return;
        }

        executeMakerCheckerDecision(req, MakerCheckerStatus.REJECTED, motif, event.acteurRejetId());
    }

    private Optional<MakerCheckerRequestEntity> resolveMakerCheckerRequest(
            UUID workflowInstanceId, String entityNameStr, String entityId) {
        if (workflowInstanceId != null) {
            Optional<MakerCheckerRequestEntity> byWf = makerCheckerRepo.findByWorkflowInstanceId(workflowInstanceId);
            if (byWf.isPresent() && byWf.get().getStatus() == MakerCheckerStatus.PENDING) {
                return byWf;
            }
        }
        if (entityNameStr != null && entityId != null) {
            try {
                MakerCheckerEntityName mcEntityName = MakerCheckerEntityName.valueOf(entityNameStr);
                List<MakerCheckerRequestEntity> pendingList = makerCheckerRepo
                        .findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(
                                entityId, mcEntityName, MakerCheckerStatus.PENDING);
                if (!pendingList.isEmpty()) {
                    return Optional.of(pendingList.get(0));
                }
            } catch (IllegalArgumentException ignored) {
                // Non-MakerChecker entity name
            }
        }
        return Optional.empty();
    }

    /**
     * Exécute la décision finale sur une requête MakerChecker sous l'identité réelle
     * du valideur (avec ses permissions effectives en base) et en appliquant strictement
     * la règle Maker != Checker.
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
        runAsValidator(decideParId, () -> {
            switch (req.getEntityName()) {
                case BANQUE -> bankAdapter.validateOrReject(input);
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
                case BUDGET_SOURCE_FINANCEMENT -> sourceFinancementAdapter.decider(
                        new DeciderDemandeInput(req.getId(), decision, notes));
                case BUDGET_PARAMETRE -> parametreBudgetaireAdapter.decider(
                        new DeciderDemandeInput(req.getId(), decision, notes));
                case BUDGET_LIGNE -> ligneBudgetaireAdapter.decider(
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

    private boolean handleDirectDomainCompletion(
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
                runAsValidator(decideParId, () ->
                        formationService.validerRallonge(id, approved, null)
                );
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
            case "ECRITURE" -> {
                if (resolveMakerCheckerRequest(null, entityName, entityId).isPresent()) {
                    yield false;
                }
                runAsValidator(decideParId, () -> {
                    if (approved) {
                        ecritureAdapter.validerEcriture(id);
                    } else {
                        ecritureAdapter.rejeterEcriture(id);
                    }
                });
                yield true;
            }
            case "DOCUMENT_GED" -> {
                if (gedLifecycleService == null) {
                    log.debug("GedLifecycleService absent du contexte : finalisation DOCUMENT_GED ignorée pour {}", id);
                    yield true;
                }
                runAsValidator(decideParId, () -> gedLifecycleService.onWorkflowDecision(id, approved, motif, null));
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
        if (validatorUserId == null) {
            throw new AccesRefuseException(
                    "Aucun valideur identifié pour appliquer la décision de workflow.");
        }

        Authentication previousAuth = SecurityContextHolder.getContext().getAuthentication();
        if (previousAuth instanceof CurrentUserAuthenticationToken currentToken) {
            boolean sameUser = currentToken.getUserData()
                    .map(UserData::userId)
                    .filter(uid -> validatorUserId.toString().equals(uid))
                    .isPresent();
            if (sameUser) {
                action.run();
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
            action.run();
        } finally {
            SecurityContextHolder.getContext().setAuthentication(previousAuth);
        }
    }
}
