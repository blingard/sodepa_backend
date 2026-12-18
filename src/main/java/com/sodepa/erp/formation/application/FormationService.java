package com.sodepa.erp.formation.application;

import com.sodepa.erp.configuration.parametres.application.ParametreConfigurationService;
import com.sodepa.erp.formation.infrastructure.entities.*;
import com.sodepa.erp.formation.infrastructure.repo.*;
import com.sodepa.erp.formation.presentation.requests.*;
import com.sodepa.erp.formation.presentation.responses.*;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.rh.infrastructure.entities.GrilleSalarialeEntity;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.rh.infrastructure.repo.GrilleSalarialeRepository;
import com.sodepa.erp.share.CodeSequenceService;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Service métier d'application implémentant la logique et les règles de gestion pour `FormationService` au sein de la SODEPA.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FormationService {

    private final FormationPlanRepository planRepository;
    private final FormationActionRepository actionRepository;
    private final FormationParticipationRepository participationRepository;
    private final StageRepository stageRepository;
    private final FormationReclassementRepository reclassementRepository;
    private final EmployeRepository employeRepository;
    private final GrilleSalarialeRepository grilleSalarialeRepository;
    private final ParametreConfigurationService configService;
    private final EligibiliteReclassement eligibilite;

    private final UtilsService utilsService;

    /** Contrôle unique des créations, pour les routes de vérification. */
    @org.springframework.beans.factory.annotation.Autowired
    @org.springframework.context.annotation.Lazy
    private com.sodepa.erp.workflow.application.creation.CreationsSousCircuit creations;

    /** Contrôle une création de plan sans rien écrire : exercice déjà couvert, doublon certain. */
    public com.sodepa.erp.share.doublons.VerificationCreation verifierCreationPlan(CreerPlanFormationRequest request) {
        utilsService.hasPermission(Permissions.MANAGE_FORMATION);
        return creations.verifier(com.sodepa.erp.formation.infrastructure.adapter.regles.ReglesCreationFormation.PLAN, request);
    }

    /** Contrôle d'une action, d'une inscription, d'un stagiaire ou d'un reclassement, sans rien écrire. */
    public com.sodepa.erp.share.doublons.VerificationCreation verifierCreationActivite(String type, Object request) {
        utilsService.hasPermission(Permissions.MANAGE_FORMATION);
        return creations.verifier(type, request);
    }

    @Autowired(required = false)
    private CodeSequenceService codeSequenceService;

    // ==========================================
    // 1. PLANS ANNUELS DE FORMATION N+1
    // ==========================================

    @Transactional(readOnly = true)
    public List<FormationPlanResponse> listerPlans() {
        utilsService.hasPermission(Permissions.VIEW_FORMATION);
        return planRepository.findAll(Sort.by(Sort.Direction.DESC, "anneeExercice"))
                .stream()
                .map(FormationPlanResponse::fromEntity)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public FormationPlanResponse obtenirPlan(UUID id) {
        utilsService.hasPermission(Permissions.VIEW_FORMATION);
        return planRepository.findById(id)
                .map(FormationPlanResponse::fromEntity)
                .orElseThrow(() -> new IllegalArgumentException("Plan de formation introuvable: " + id));
    }

    @Transactional
    @com.sodepa.erp.workflow.application.operations.SousCircuit(operation = "FORM_CREATION_PLAN",
            libelle = "Création d'un plan annuel de formation", permission = Permissions.MANAGE_FORMATION,
            decision = Permissions.MANAGE_FORMATION, creation = com.sodepa.erp.formation.infrastructure.adapter.regles.ReglesCreationFormation.PLAN)
    public FormationPlanResponse creerPlan(CreerPlanFormationRequest request) {
        utilsService.hasPermission(Permissions.MANAGE_FORMATION);
        if (planRepository.findByAnneeExercice(request.getAnneeExercice()).isPresent()) {
            throw new IllegalArgumentException("Un plan de formation existe déjà pour l'exercice " + request.getAnneeExercice());
        }

        FormationPlanEntity plan = FormationPlanEntity.builder()
                .id(UUID.randomUUID())
                .anneeExercice(request.getAnneeExercice())
                .intitule(request.getIntitule())
                .budgetTotalPrevu(request.getBudgetTotalPrevu() != null ? request.getBudgetTotalPrevu() : BigDecimal.ZERO)
                .statut(StatutPlanFormation.BROUILLON)
                .visaSdrh(false)
                .visaDaf(false)
                .approbationDg(false)
                .observations(request.getObservations())
                .actions(new ArrayList<>())
                .build();

        return FormationPlanResponse.fromEntity(planRepository.save(plan));
    }

    @Transactional
    @com.sodepa.erp.workflow.application.operations.SousCircuit(operation = "FORM_AJOUT_ACTION",
            libelle = "Ajout d'une action au plan de formation",
            permission = Permissions.MANAGE_FORMATION, decision = Permissions.MANAGE_FORMATION,
            creation = com.sodepa.erp.formation.infrastructure.adapter.regles.ReglesCreationActivitesFormation.ACTION)
    public FormationActionResponse ajouterAction(CreerActionFormationRequest request) {
        utilsService.hasPermission(Permissions.MANAGE_FORMATION);
        FormationPlanEntity plan = planRepository.findById(request.getPlanId())
                .orElseThrow(() -> new IllegalArgumentException("Plan de formation introuvable: " + request.getPlanId()));

        long count = CodeSequenceService.nextOrCount(codeSequenceService, "seq_code_formation_action", actionRepository::count);
        String code = String.format("ACT-FORM-%d-%03d", plan.getAnneeExercice(), count);

        FormationActionEntity action = FormationActionEntity.builder()
                .id(UUID.randomUUID())
                .plan(plan)
                .code(code)
                .theme(request.getTheme())
                .domaine(request.getDomaine())
                .publicCible(request.getPublicCible())
                .organismeFormateur(request.getOrganismeFormateur())
                .typeFormateur(request.getTypeFormateur() != null ? request.getTypeFormateur() : "EXTERNE")
                .lieu(request.getLieu())
                .dateDebut(request.getDateDebut())
                .dateFin(request.getDateFin())
                .dureeHeures(request.getDureeHeures())
                .coutEstimatifFcfa(request.getCoutEstimatifFcfa() != null ? request.getCoutEstimatifFcfa() : BigDecimal.ZERO)
                .donneDroitReclassement(request.isDonneDroitReclassement())
                .participations(new ArrayList<>())
                .build();

        plan.getActions().add(action);
        // Mise à jour automatique du coût total estimatif du plan
        BigDecimal total = plan.getActions().stream()
                .map(FormationActionEntity::getCoutEstimatifFcfa)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        plan.setBudgetTotalPrevu(total);
        planRepository.save(plan);

        return FormationActionResponse.fromEntity(actionRepository.save(action));
    }

    // Le plan reçoit trois visas, dans l'ordre SDRH, DAF puis DG, de trois
    // personnes distinctes : c'est ce qui en fait un contrôle. Chaque visa
    // retient son auteur pour que le suivant puisse le vérifier.

    @Transactional
    public FormationPlanResponse viserSdrh(UUID planId) {
        utilsService.hasPermission(Permissions.VISER_PLAN_FORMATION_SDRH);
        FormationPlanEntity plan = getPlanOrThrow(planId);
        if (plan.isVisaSdrh()) {
            throw new ConflitMetierException("VISA_DEJA_APPOSE", "Le plan de formation porte déjà le visa du SDRH.");
        }
        plan.setVisaSdrh(true);
        plan.setVisaSdrhPar(signataire());
        plan.setStatut(StatutPlanFormation.SOUMIS_DAF);
        return FormationPlanResponse.fromEntity(planRepository.save(plan));
    }

    @Transactional
    public FormationPlanResponse viserDaf(UUID planId) {
        utilsService.hasPermission(Permissions.VISER_PLAN_FORMATION_DAF);
        FormationPlanEntity plan = getPlanOrThrow(planId);
        if (plan.isVisaDaf()) {
            throw new ConflitMetierException("VISA_DEJA_APPOSE", "Le plan de formation porte déjà le visa du DAF.");
        }
        if (!plan.isVisaSdrh()) {
            throw new ConflitMetierException("VISA_PRECEDENT_MANQUANT",
                    "Le DAF ne peut viser le plan de formation qu'après le visa du SDRH.");
        }
        UUID signataire = signataire();
        exigerSignataireDistinct(signataire, plan.getVisaSdrhPar(), "le visa du SDRH");
        plan.setVisaDaf(true);
        plan.setVisaDafPar(signataire);
        return FormationPlanResponse.fromEntity(planRepository.save(plan));
    }

    @Transactional
    public FormationPlanResponse approuverDg(UUID planId) {
        utilsService.hasPermission(Permissions.APPROUVER_PLAN_FORMATION_DG);
        FormationPlanEntity plan = getPlanOrThrow(planId);
        if (plan.isApprobationDg()) {
            throw new ConflitMetierException("VISA_DEJA_APPOSE", "Le plan de formation est déjà approuvé par le DG.");
        }
        if (!plan.isVisaDaf()) {
            throw new ConflitMetierException("VISA_PRECEDENT_MANQUANT",
                    "Le DG ne peut approuver le plan de formation qu'après les visas du SDRH et du DAF.");
        }
        UUID signataire = signataire();
        exigerSignataireDistinct(signataire, plan.getVisaSdrhPar(), "le visa du SDRH");
        exigerSignataireDistinct(signataire, plan.getVisaDafPar(), "le visa du DAF");
        plan.setApprobationDg(true);
        plan.setApprobationDgPar(signataire);
        plan.setDateApprobationDg(LocalDate.now());
        plan.setStatut(StatutPlanFormation.VALIDE_DG);
        return FormationPlanResponse.fromEntity(planRepository.save(plan));
    }

    /**
     * Appose le visa qui manque au plan, et lui seul. Appelé à l'issue d'un
     * circuit de workflow, sous l'identité de son dernier valideur : un circuit
     * ne vaut qu'un visa, il en faut trois pour approuver le plan.
     */
    @Transactional
    public FormationPlanResponse apposerVisaSuivant(UUID planId) {
        FormationPlanEntity plan = getPlanOrThrow(planId);
        if (!plan.isVisaSdrh()) {
            return viserSdrh(planId);
        }
        if (!plan.isVisaDaf()) {
            return viserDaf(planId);
        }
        return approuverDg(planId);
    }

    /** Utilisateur qui appose le visa ; absent hors requête authentifiée (démarrage, tests). */
    private UUID signataire() {
        return utilsService.getCurrentUserIdOrNull();
    }

    private static void exigerSignataireDistinct(UUID signataire, UUID auteurPrecedent, String visaPrecedent) {
        if (signataire != null && signataire.equals(auteurPrecedent)) {
            throw new ConflitMetierException("VISAS_MEME_PERSONNE",
                    "Vous avez déjà apposé " + visaPrecedent + " sur ce plan de formation : "
                            + "le visa suivant doit venir d'une autre personne.");
        }
    }

    // ==========================================
    // 2. PARTICIPATION AUX FORMATIONS
    // ==========================================

    /**
     * Inscriptions aux actions de formation, filtrées par action et/ou par
     * agent ; toutes sans filtre. Triées par code d'action puis matricule.
     */
    @Transactional(readOnly = true)
    public List<InscriptionFormationResponse> listerInscriptions(UUID actionId, UUID employeId) {
        utilsService.hasPermission(Permissions.VIEW_FORMATION);
        List<FormationParticipationEntity> inscriptions = actionId != null
                ? participationRepository.findByActionId(actionId)
                : employeId != null ? participationRepository.findByEmployeId(employeId)
                : participationRepository.findAll();
        java.util.Comparator<InscriptionFormationResponse> ordre = java.util.Comparator.comparing(
                        InscriptionFormationResponse::actionCode, java.util.Comparator.nullsLast(String::compareTo))
                .thenComparing(InscriptionFormationResponse::employeMatricule, java.util.Comparator.nullsLast(String::compareTo));
        return inscriptions.stream()
                .filter(p -> employeId == null || (p.getEmploye() != null && employeId.equals(p.getEmploye().getId())))
                .map(InscriptionFormationResponse::fromEntity)
                .sorted(ordre)
                .toList();
    }

    @Transactional
    @com.sodepa.erp.workflow.application.operations.SousCircuit(operation = "FORM_INSCRIPTION",
            libelle = "Inscription d'un agent à une formation",
            permission = Permissions.MANAGE_FORMATION, decision = Permissions.MANAGE_FORMATION,
            creation = com.sodepa.erp.formation.infrastructure.adapter.regles.ReglesCreationActivitesFormation.INSCRIPTION)
    public void inscrireEmploye(InscrireEmployeFormationRequest request) {
        utilsService.hasPermission(Permissions.MANAGE_FORMATION);
        FormationActionEntity action = actionRepository.findById(request.getActionId())
                .orElseThrow(() -> new IllegalArgumentException("Action de formation introuvable: " + request.getActionId()));

        EmployeEntity employe = employeRepository.findById(request.getEmployeId())
                .orElseThrow(() -> new IllegalArgumentException("Employé introuvable: " + request.getEmployeId()));

        FormationParticipationEntity part = FormationParticipationEntity.builder()
                .id(UUID.randomUUID())
                .action(action)
                .employe(employe)
                .noteEvaluationChaud(request.getNoteEvaluationChaud())
                .attestationDelivree(request.isAttestationDelivree())
                .avisHierarchique(request.getAvisHierarchique() != null ? request.getAvisHierarchique() : "FAVORABLE")
                .build();

        participationRepository.save(part);
    }

    // ==========================================
    // 3. STAGES ACADÉMIQUES ET PROFESSIONNELS
    // ==========================================

    @Transactional(readOnly = true)
    public Page<StageResponse> listerStages(StatutStage statut, Pageable pageable) {
        utilsService.hasPermission(Permissions.VIEW_FORMATION);
        Page<StageEntity> page = statut != null
                ? stageRepository.findByStatut(statut, pageable)
                : stageRepository.findAll(pageable);
        return page.map(StageResponse::fromEntity);
    }

    @Transactional
    @com.sodepa.erp.workflow.application.operations.SousCircuit(operation = "FORM_STAGIAIRE",
            libelle = "Enregistrement d'un stagiaire",
            permission = Permissions.MANAGE_FORMATION, decision = Permissions.MANAGE_FORMATION,
            creation = com.sodepa.erp.formation.infrastructure.adapter.regles.ReglesCreationActivitesFormation.STAGIAIRE)
    public StageResponse enregistrerStagiaire(EnregistrerStagiaireRequest request) {
        utilsService.hasPermission(Permissions.MANAGE_FORMATION);
        long count = CodeSequenceService.nextOrCount(codeSequenceService, "seq_code_stage", stageRepository::count);
        int annee = request.getDateDebut().getYear();
        String code = String.format("STG-%d-%04d", annee, count);

        StageEntity stage = StageEntity.builder()
                .id(UUID.randomUUID())
                .codeDossier(code)
                .nomPrenomStagiaire(request.getNomPrenomStagiaire())
                .etablissementOrigine(request.getEtablissementOrigine())
                .niveauEtude(request.getNiveauEtude())
                .typeStage(request.getTypeStage())
                .structureAccueil(request.getStructureAccueil())
                .encadreurNom(request.getEncadreurNom())
                .dateDebut(request.getDateDebut())
                .dateFin(request.getDateFin())
                .lettreAdmissionRef(request.getLettreAdmissionRef() != null ? request.getLettreAdmissionRef() : "ADMIS-SODEPA-" + code)
                .statut(StatutStage.EN_COURS)
                .rallongeAccordee(false)
                .build();

        return StageResponse.fromEntity(stageRepository.save(stage));
    }

    @Transactional
    @com.sodepa.erp.workflow.application.operations.SousCircuit(operation = "FORM_DEMANDE_RALLONGE",
            libelle = "Demande de rallonge de stage",
            permission = Permissions.MANAGE_FORMATION, decision = Permissions.MANAGE_FORMATION)
    public StageResponse demanderRallongeStage(DemanderRallongeStageRequest request) {
        utilsService.hasPermission(Permissions.MANAGE_FORMATION);
        StageEntity stage = stageRepository.findById(request.getStageId())
                .orElseThrow(() -> new IllegalArgumentException("Stage introuvable: " + request.getStageId()));

        LocalDate dateDemande = LocalDate.now();
        LocalDate finPrevue = stage.getDateFin();

        // Règle formelle SODEPA : toute demande doit parvenir au moins 2 semaines (14 jours) avant la fin
        long joursRestants = ChronoUnit.DAYS.between(dateDemande, finPrevue);
        int delaiMinJours = configService.getInt("formation.delai_forclusion_stage_jours", 14);
        if (joursRestants < delaiMinJours) {
            stage.setStatut(StatutStage.REJETE);
            stageRepository.save(stage);
            throw new IllegalArgumentException(String.format(
                    "Demande de rallonge rejetée d'office selon le manuel de procédures SODEPA : " +
                    "déposée à %d jours de l'échéance (minimum obligatoire : %d jours / 2 semaines avant la fin).", joursRestants, delaiMinJours));
        }

        stage.setDateDemandeRallonge(dateDemande);
        stage.setStatut(StatutStage.RALLONGE_DEMANDEE);
        return StageResponse.fromEntity(stageRepository.save(stage));
    }

    @Transactional
    public StageResponse validerRallonge(UUID stageId, boolean accord, LocalDate nouvelleDateFin) {
        utilsService.hasPermission(Permissions.ACCORDER_RALLONGE_STAGE_DG);
        StageEntity stage = stageRepository.findById(stageId)
                .orElseThrow(() -> new IllegalArgumentException("Stage introuvable: " + stageId));

        if (accord) {
            stage.setRallongeAccordee(true);
            stage.setStatut(StatutStage.RALLONGE_ACCORDEE);
            if (nouvelleDateFin != null) {
                stage.setDateFin(nouvelleDateFin);
            }
        } else {
            stage.setRallongeAccordee(false);
            stage.setStatut(StatutStage.REJETE);
        }

        return StageResponse.fromEntity(stageRepository.save(stage));
    }

    @Transactional
    @com.sodepa.erp.workflow.application.operations.SousCircuit(operation = "FORM_CLOTURE_STAGE",
            libelle = "Clôture d'un stage",
            permission = Permissions.MANAGE_FORMATION, decision = Permissions.MANAGE_FORMATION, objet = 0)
    public StageResponse cloturerStage(UUID stageId) {
        utilsService.hasPermission(Permissions.MANAGE_FORMATION);
        StageEntity stage = stageRepository.findById(stageId)
                .orElseThrow(() -> new IllegalArgumentException("Stage introuvable: " + stageId));

        stage.setStatut(StatutStage.TERMINE);
        return StageResponse.fromEntity(stageRepository.save(stage));
    }

    // ==========================================
    // 4. RECLASSEMENTS INDICIAIRES POST-FORMATION
    // ==========================================

    @Transactional(readOnly = true)
    public List<FormationReclassementResponse> listerReclassements() {
        utilsService.hasPermission(Permissions.VIEW_FORMATION);
        return reclassementRepository.findAll(Sort.by(Sort.Direction.DESC, "dateEffet"))
                .stream()
                .map(FormationReclassementResponse::fromEntity)
                .collect(Collectors.toList());
    }

    @Transactional
    @com.sodepa.erp.workflow.application.operations.SousCircuit(operation = "FORM_RECLASSEMENT",
            libelle = "Proposition de reclassement",
            permission = Permissions.MANAGE_FORMATION, decision = Permissions.MANAGE_FORMATION,
            creation = com.sodepa.erp.formation.infrastructure.adapter.regles.ReglesCreationActivitesFormation.RECLASSEMENT)
    public FormationReclassementResponse proposerReclassement(ProposerReclassementRequest request) {
        utilsService.hasPermission(Permissions.MANAGE_FORMATION);
        EmployeEntity employe = employeRepository.findById(request.getEmployeId())
                .orElseThrow(() -> new IllegalArgumentException("Employé introuvable: " + request.getEmployeId()));

        // Calcul de l'ancienneté réelle, au jour de la création
        int ancienneteAnnees = EligibiliteReclassement.anciennete(employe.getDateEmbauche(), LocalDate.now());

        // Règles formelles SODEPA (ancienneté >= 5 ans, formation >= 18 mois, configurables) :
        // déjà contrôlées à la soumission, contrôlées de nouveau ici, au jour de la création réelle.
        String refus = eligibilite.refusAnciennete(employe.getDateEmbauche());
        if (refus == null) {
            refus = eligibilite.refusDuree(request.getDureeFormationMois());
        }
        if (refus != null) {
            throw new IllegalArgumentException(refus);
        }

        GrilleSalarialeEntity grilleActuelle = employe.getGrilleSalariale();
        int catActuelle = grilleActuelle != null ? grilleActuelle.getCategorie() : 1;
        String echActuel = grilleActuelle != null ? grilleActuelle.getEchelon() : "A";

        FormationReclassementEntity reclassement = FormationReclassementEntity.builder()
                .id(UUID.randomUUID())
                .employe(employe)
                .intituleDiplomeFormation(request.getIntituleDiplomeFormation())
                .dureeFormationMois(request.getDureeFormationMois())
                .ancienneteAnnees(ancienneteAnnees)
                .ancienneCategorie(catActuelle)
                .ancienEchelon(echActuel)
                .nouvelleCategorie(request.getNouvelleCategorie())
                .nouvelEchelon(request.getNouvelEchelon())
                .decisionDgRef(request.getDecisionDgRef())
                .dateEffet(request.getDateEffet() != null ? request.getDateEffet() : LocalDate.now())
                .valideDg(false)
                .build();

        return FormationReclassementResponse.fromEntity(reclassementRepository.save(reclassement));
    }

    @Transactional
    public FormationReclassementResponse validerReclassementDg(UUID reclassementId) {
        utilsService.hasPermission(Permissions.VALIDER_RECLASSEMENT_DG);
        FormationReclassementEntity reclassement = reclassementRepository.findById(reclassementId)
                .orElseThrow(() -> new IllegalArgumentException("Dossier de reclassement introuvable: " + reclassementId));

        GrilleSalarialeEntity nouvelleGrille = grilleSalarialeRepository
                .findByCategorieAndEchelon(reclassement.getNouvelleCategorie(), reclassement.getNouvelEchelon())
                .orElseThrow(() -> new IllegalArgumentException(String.format("Échelon de grille introuvable : Catégorie %d, Échelon %s",
                        reclassement.getNouvelleCategorie(), reclassement.getNouvelEchelon())));

        EmployeEntity employe = reclassement.getEmploye();
        employe.setGrilleSalariale(nouvelleGrille);
        employeRepository.save(employe);

        reclassement.setValideDg(true);
        reclassement.setDecisionDgRef("DEC-DG-RECLASS-" + LocalDate.now().getYear() + "-" + employe.getMatricule());
        FormationReclassementEntity saved = reclassementRepository.save(reclassement);

        log.info("Reclassement validé par le DG pour l'employé {} : promu en Catégorie {} Échelon {} (Nouveau salaire base: {} FCFA)",
                employe.getMatricule(), nouvelleGrille.getCategorie(), nouvelleGrille.getEchelon(), nouvelleGrille.getSalaireBase());

        return FormationReclassementResponse.fromEntity(saved);
    }

    private FormationPlanEntity getPlanOrThrow(UUID id) {
        return planRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Plan de formation introuvable: " + id));
    }
}
