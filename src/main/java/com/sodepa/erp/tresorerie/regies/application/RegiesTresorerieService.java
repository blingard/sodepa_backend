package com.sodepa.erp.tresorerie.regies.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.audit.application.inputs.MakerCheckerMessageInput;
import com.sodepa.erp.audit.application.usecase.AuditEventPublisher;
import com.sodepa.erp.comptabilite.generale.application.inputs.ValidateOrRejectSubmissionInput;
import com.sodepa.erp.configuration.parametres.application.ParametreConfigurationService;
import com.sodepa.erp.workflow.application.WorkflowService;
import com.sodepa.erp.share.CodeSequenceService;
import com.sodepa.erp.share.MakerCheckerOutput;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.tresorerie.regies.infrastructure.entities.*;
import com.sodepa.erp.tresorerie.regies.infrastructure.repo.*;
import com.sodepa.erp.tresorerie.regies.presentation.requests.*;
import com.sodepa.erp.tresorerie.regies.presentation.responses.*;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Service métier d'application implémentant la logique et les règles de gestion pour `RegiesTresorerieService` au sein de la SODEPA.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RegiesTresorerieService {

    private final TresorerieRegieRepository regieRepository;
    private final TresorerieRegieApprovisionnementRepository approvRepository;
    private final TresorerieRegieDepenseRepository depenseRepository;
    private final ParametreConfigurationService configService;
    private final WorkflowService workflowService;
    private final UtilsService utilsService;
    private final ObjectMapper objectMapper;
    private final AuditEventPublisher auditEventPublisher;
    private final com.sodepa.erp.workflow.application.creation.ControleCreation controleCreation;
    private final com.sodepa.erp.tresorerie.regies.infrastructure.adapter.regles.RegleCreationApprovisionnementRegie regleApprovisionnement;
    private final com.sodepa.erp.tresorerie.regies.infrastructure.adapter.regles.RegleCreationDepenseRegie regleDepense;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private CodeSequenceService codeSequenceService;

    public boolean canValidate(Permissions permission) {
        try {
            utilsService.hasPermission(permission);
            return true;
        } catch (Exception e) {
            return false;
        }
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

    @Transactional(readOnly = true)
    public List<TresorerieRegieResponse> listerRegies() {
        utilsService.hasPermission(Permissions.VIEW_REGIE);
        return regieRepository.findAll(Sort.by(Sort.Direction.ASC, "nom"))
                .stream()
                .map(TresorerieRegieResponse::fromEntity)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public TresorerieRegieResponse obtenirRegie(UUID id) {
        utilsService.hasPermission(Permissions.VIEW_REGIE);
        return regieRepository.findById(id)
                .map(TresorerieRegieResponse::fromEntity)
                .orElseThrow(() -> new IllegalArgumentException("Régie introuvable: " + id));
    }

    @Transactional
    public TresorerieRegieApprovisionnementResponse creerDemandeApprovisionnement(CreerDemandeApprovisionnementRequest request) {
        utilsService.hasPermission(Permissions.CREATE_APPROVISIONNEMENT);
        // Régie active, plafond respecté ; demande de la même régie en attente : doublon probable, à motiver.
        com.sodepa.erp.share.doublons.SignalementDoublon doublon =
                controleCreation.exiger(regleApprovisionnement, request, request.getMotifDoublon());
        TresorerieRegieEntity regie = regieRepository.findById(request.getRegieId())
                .orElseThrow(() -> new IllegalArgumentException("Régie introuvable: " + request.getRegieId()));

        // Le numéro est attribué à la création réelle : un rejet ne consomme aucun numéro.
        String numero = null;
        UUID id = UUID.randomUUID();

        Map<String, Object> payload = new HashMap<>(objectMapper.convertValue(request, Map.class));
        payload.remove("motifDoublon");
        payload.put("id", id.toString());

        UUID uuid = workflowService.submitChange(
                MakerCheckerEntityName.REGIE_APPROVISIONNEMENT,
                id.toString(),
                payload,
                MakerCheckerOperationType.CREATE,
                null,
                doublon
        );
        log.info("Demande d'approvisionnement régie {} soumise au Maker-Checker (Ticket: {})", id, uuid);

        trackClickHouse(MakerCheckerEntityName.REGIE_APPROVISIONNEMENT.name(), id.toString(), Map.of(
                "action", "SOUMISSION_CREER_APPROVISIONNEMENT",
                "regie", regie.getNom(),
                "montant", request.getMontantDemandeFcfa(),
                "ticket", uuid.toString()
        ));

        return approvRepository.findById(id)
                .map(TresorerieRegieApprovisionnementResponse::fromEntity)
                .orElseGet(() -> TresorerieRegieApprovisionnementResponse.builder()
                        .id(id)
                        .numeroDemande(numero)
                        .regieId(regie.getId())
                        .regieNom(regie.getNom())
                        .montantDemandeFcfa(request.getMontantDemandeFcfa())
                        .soldeAvantApprov(regie.getSoldeActuelFcfa())
                        .motifReapprovisionnement(request.getMotifReapprovisionnement())
                        .etatJustificatifsDepenses(request.getEtatJustificatifsDepenses())
                        .montantJustificatifsValides(request.getMontantJustificatifsValides() != null ? request.getMontantJustificatifsValides() : BigDecimal.ZERO)
                        .dateDemande(LocalDate.now())
                        .statut(StatutApprovisionnementRegie.EN_ATTENTE_DAF)
                        .signatureDaf(false)
                        .signatureDg(false)
                        .build());
    }

    /** Contrôle une demande d'approvisionnement sans rien écrire : régie, plafond, demande en attente. */
    @Transactional(readOnly = true)
    public com.sodepa.erp.share.doublons.VerificationCreation verifierCreationApprovisionnement(
            CreerDemandeApprovisionnementRequest request) {
        utilsService.hasPermission(Permissions.CREATE_APPROVISIONNEMENT);
        return controleCreation.verifier(regleApprovisionnement, request);
    }

    /**
     * Numéro {@code APPROV-<régie>-AAAA-NNNN} d'une demande créée, de la séquence
     * {@code seq_code_regie_approv} ; une demande soumise avant l'attribution à
     * la création porte encore le sien, gardé s'il est libre.
     */
    private String numeroApprovisionnement(TresorerieRegieEntity regie, String demande) {
        if (demande != null && !demande.isBlank() && approvRepository.findByNumeroDemande(demande).isEmpty()) {
            return demande;
        }
        String numero;
        do {
            long rang = CodeSequenceService.nextOrCount(codeSequenceService, "seq_code_regie_approv", approvRepository::count);
            numero = String.format("APPROV-%s-%d-%04d", regie.getCode().replace("REGIE_", ""), LocalDate.now().getYear(), rang);
        } while (approvRepository.findByNumeroDemande(numero).isPresent());
        return numero;
    }

    /**
     * Crée une demande d'approvisionnement au terme d'un circuit de validation,
     * comme à l'acceptation : elle attend encore les signatures du DAF puis du DG.
     *
     * @return identifiant de la demande créée
     */
    @Transactional
    public UUID creerApprovisionnementDepuisCircuit(CreerDemandeApprovisionnementRequest request) {
        UUID id = UUID.randomUUID();
        Map<String, Object> payload = new HashMap<>(objectMapper.convertValue(request, Map.class));
        payload.remove("motifDoublon");
        creationApprovisionnement(payload, id);
        return id;
    }

    private TresorerieRegieApprovisionnementEntity creationApprovisionnement(Map<String, Object> payload, UUID approvId) {
        UUID regieId = UUID.fromString(payload.get("regieId").toString());
        BigDecimal montantDemande = new BigDecimal(payload.get("montantDemandeFcfa").toString());
        // Règles rejouées : la régie a pu être désactivée, ou son solde monter, pendant l'attente.
        controleCreation.exigerALaCreation(regleApprovisionnement, CreerDemandeApprovisionnementRequest.builder()
                .regieId(regieId).montantDemandeFcfa(montantDemande).build());
        TresorerieRegieEntity regie = regieRepository.findById(regieId)
                .orElseThrow(() -> new IllegalArgumentException("Régie introuvable: " + regieId));

        String numeroDemande = numeroApprovisionnement(regie, (String) payload.get("numeroDemande"));
        String motif = (String) payload.get("motifReapprovisionnement");
        String justificatifs = (String) payload.get("etatJustificatifsDepenses");
        BigDecimal montantJustif = payload.get("montantJustificatifsValides") != null
                ? new BigDecimal(payload.get("montantJustificatifsValides").toString())
                : BigDecimal.ZERO;

        TresorerieRegieApprovisionnementEntity entity = TresorerieRegieApprovisionnementEntity.builder()
                .id(approvId)
                .numeroDemande(numeroDemande)
                .regie(regie)
                .montantDemandeFcfa(montantDemande)
                .soldeAvantApprov(regie.getSoldeActuelFcfa())
                .motifReapprovisionnement(motif)
                .etatJustificatifsDepenses(justificatifs)
                .montantJustificatifsValides(montantJustif)
                .dateDemande(LocalDate.now())
                .statut(StatutApprovisionnementRegie.EN_ATTENTE_DAF)
                .signatureDaf(false)
                .signatureDg(false)
                .build();

        return approvRepository.save(entity);
    }

    @Transactional
    public void validateOrRejectApprovisionnement(ValidateOrRejectSubmissionInput input) {
        utilsService.hasPermission(Permissions.VALIDATE_APPROVISIONNEMENT);
        MakerCheckerOutput checkerOutput = workflowService.findById(input.id(), MakerCheckerEntityName.REGIE_APPROVISIONNEMENT);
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
            log.info("Demande d'approvisionnement régie rejetée par Checker {}. Ticket: {}", checkerId, checkerOutput.id());
        } else if (MakerCheckerStatus.ACCEPTED.equals(newStatus)) {
            UUID approvId = UUID.fromString(checkerOutput.entityPk());
            if (checkerOutput.checkerOperationType() == MakerCheckerOperationType.CREATE) {
                creationApprovisionnement(checkerOutput.payload(), approvId);
            }
            workflowService.update(checkerOutput.id(), input.decision(), input.notes(), checkerId.toString());
            log.info("Demande d'approvisionnement régie approuvée par Checker {}. Ticket: {}, Approv PK: {}", checkerId, checkerOutput.id(), approvId);
        }
    }

    /**
     * Premier visa de la double signature, au titre du DAF.
     * <p>
     * Exige {@link Permissions#SIGNER_DAF_APPROVISIONNEMENT}, distincte de la
     * signature DG, et enregistre le signataire : c'est lui que
     * {@link #signerDgEtDebloquer} compare pour refuser qu'une même personne
     * appose les deux signatures.
     * </p>
     */
    @Transactional
    public TresorerieRegieApprovisionnementResponse signerDaf(UUID approvId) {
        utilsService.hasPermission(Permissions.SIGNER_DAF_APPROVISIONNEMENT);
        TresorerieRegieApprovisionnementEntity entity = chargerApprovisionnement(approvId);

        if (entity.getStatut() != StatutApprovisionnementRegie.EN_ATTENTE_DAF || entity.isSignatureDaf()) {
            throw new ConflitMetierException("APPROVISIONNEMENT_PAS_EN_ATTENTE_DAF",
                    "La demande " + entity.getNumeroDemande() + " n'attend pas le visa du DAF : elle a déjà été visée ou n'est plus à ce stade.");
        }

        entity.setSignatureDaf(true);
        entity.setDateSignatureDaf(Instant.now());
        entity.setSignataireDafId(signataireCourant());
        entity.setStatut(StatutApprovisionnementRegie.EN_ATTENTE_DG);

        log.info("Approvisionnement {} visé par le DAF, en attente de la signature du Directeur Général", entity.getNumeroDemande());
        return TresorerieRegieApprovisionnementResponse.fromEntity(approvRepository.save(entity));
    }

    /**
     * Seconde signature, au titre du DG, qui débloque les fonds et crédite la caisse.
     * <p>
     * Exige {@link Permissions#SIGNER_DG_APPROVISIONNEMENT} et refuse le
     * signataire du visa DAF : une habilitation cumulée par erreur (profil,
     * délégation, dérogation) ne doit pas suffire à débloquer seul des fonds.
     * </p>
     */
    @Transactional
    public TresorerieRegieApprovisionnementResponse signerDgEtDebloquer(UUID approvId, String referenceVirement) {
        utilsService.hasPermission(Permissions.SIGNER_DG_APPROVISIONNEMENT);
        TresorerieRegieApprovisionnementEntity entity = chargerApprovisionnement(approvId);

        if (entity.getStatut() == StatutApprovisionnementRegie.APPROUVE_APPROVISIONNE || entity.isSignatureDg()) {
            throw new ConflitMetierException("APPROVISIONNEMENT_DEJA_DEBLOQUE",
                    "La demande " + entity.getNumeroDemande() + " a déjà été approuvée et ses fonds débloqués.");
        }
        if (!entity.isSignatureDaf() || entity.getStatut() != StatutApprovisionnementRegie.EN_ATTENTE_DG) {
            throw new ConflitMetierException("VISA_DAF_REQUIS",
                    "La double signature est obligatoire : le visa préalable du DAF est requis.");
        }
        UUID signataireDg = signataireCourant();
        if (signataireDg.equals(entity.getSignataireDafId())) {
            throw new ConflitMetierException("DOUBLE_SIGNATURE_MEME_PERSONNE",
                    "Vous avez déjà visé cette demande au titre du DAF : la signature DG doit être apposée par une autre personne.");
        }

        entity.setSignatureDg(true);
        entity.setDateSignatureDg(Instant.now());
        entity.setSignataireDgId(signataireDg);
        entity.setReferenceVirementBanque(referenceVirement != null ? referenceVirement : "VIR-SODEPA-" + System.currentTimeMillis());
        entity.setDateEffetDeblocage(LocalDate.now());
        entity.setStatut(StatutApprovisionnementRegie.APPROUVE_APPROVISIONNE);

        // Créditer la caisse de régie
        TresorerieRegieEntity regie = entity.getRegie();
        regie.setSoldeActuelFcfa(regie.getSoldeActuelFcfa().add(entity.getMontantDemandeFcfa()));
        regieRepository.save(regie);

        log.info("Approvisionnement {} validé par le DG (Double signature confirmée). Caisse {} créditée de {}",
                entity.getNumeroDemande(), regie.getNom(), entity.getMontantDemandeFcfa());

        return TresorerieRegieApprovisionnementResponse.fromEntity(approvRepository.save(entity));
    }

    private TresorerieRegieApprovisionnementEntity chargerApprovisionnement(UUID approvId) {
        return approvRepository.findById(approvId)
                .orElseThrow(() -> new RessourceIntrouvableException("Demande d'approvisionnement introuvable : " + approvId));
    }

    /** Identifiant de l'utilisateur connecté, qui signe. */
    private UUID signataireCourant() {
        return UUID.fromString(utilsService.getCurrentUserData().userId());
    }

    @Transactional
    public TresorerieRegieDepenseResponse enregistrerDepense(EnregistrerDepenseRegieRequest request) {
        utilsService.hasPermission(Permissions.CREATE_DEPENSE_REGIE);
        // Régie active, plafond et solde ; même dépense le même jour : doublon probable, à motiver.
        com.sodepa.erp.share.doublons.SignalementDoublon doublon =
                controleCreation.exiger(regleDepense, request, request.getMotifDoublon());
        TresorerieRegieEntity regie = regieRepository.findById(request.getRegieId())
                .orElseThrow(() -> new IllegalArgumentException("Régie introuvable: " + request.getRegieId()));

        // Le numéro de pièce est attribué à la création réelle : un rejet ne consomme aucun numéro.
        String numeroPiece = null;
        UUID id = UUID.randomUUID();

        Map<String, Object> payload = new HashMap<>(objectMapper.convertValue(request, Map.class));
        payload.remove("motifDoublon");
        payload.put("id", id.toString());

        UUID uuid = workflowService.submitChange(
                MakerCheckerEntityName.REGIE_DEPENSE,
                id.toString(),
                payload,
                MakerCheckerOperationType.CREATE,
                null,
                doublon
        );
        log.info("Dépense régie {} soumise au Maker-Checker (Ticket: {})", id, uuid);

        trackClickHouse(MakerCheckerEntityName.REGIE_DEPENSE.name(), id.toString(), Map.of(
                "action", "SOUMISSION_CREER_DEPENSE_REGIE",
                "regie", regie.getNom(),
                "montant", request.getMontantDepenseFcfa(),
                "ticket", uuid.toString()
        ));

        return depenseRepository.findById(id)
                .map(TresorerieRegieDepenseResponse::fromEntity)
                .orElseGet(() -> TresorerieRegieDepenseResponse.builder()
                        .id(id)
                        .numeroPiece(numeroPiece)
                        .regieId(regie.getId())
                        .regieNom(regie.getNom())
                        .dateDepense(request.getDateDepense() != null ? request.getDateDepense() : LocalDate.now())
                        .beneficiaire(request.getBeneficiaire())
                        .motif(request.getMotif())
                        .imputationBudgetaire(request.getImputationBudgetaire())
                        .ligneBudgetaireId(request.getLigneBudgetaireId())
                        .montantDepenseFcfa(request.getMontantDepenseFcfa())
                        .justificatifRef(request.getJustificatifRef() != null ? request.getJustificatifRef() : "Bon de caisse régie")
                        .justifie(true)
                        .build());
    }

    /**
     * Numéro de pièce {@code DEP-<régie>-AAAA-NNNNN} d'une dépense créée, de la
     * séquence {@code seq_code_regie_depense} ; une demande soumise avant
     * l'attribution à la création porte encore le sien, gardé s'il est libre.
     */
    private String numeroPiece(TresorerieRegieEntity regie, String demande) {
        if (demande != null && !demande.isBlank() && depenseRepository.findByNumeroPiece(demande).isEmpty()) {
            return demande;
        }
        String numero;
        do {
            long rang = CodeSequenceService.nextOrCount(codeSequenceService, "seq_code_regie_depense", depenseRepository::count);
            numero = String.format("DEP-%s-%d-%05d", regie.getCode().replace("REGIE_", ""), LocalDate.now().getYear(), rang);
        } while (depenseRepository.findByNumeroPiece(numero).isPresent());
        return numero;
    }

    /** Contrôle une dépense de régie sans rien écrire : régie, plafond, solde, dépense ressemblante. */
    @Transactional(readOnly = true)
    public com.sodepa.erp.share.doublons.VerificationCreation verifierCreationDepense(EnregistrerDepenseRegieRequest request) {
        utilsService.hasPermission(Permissions.CREATE_DEPENSE_REGIE);
        return controleCreation.verifier(regleDepense, request);
    }

    /**
     * Enregistre une dépense de régie au terme d'un circuit de validation :
     * mêmes règles qu'à la soumission, même écriture qu'à l'acceptation (la
     * caisse est débitée), à la date saisie.
     *
     * @return identifiant de la dépense créée
     */
    @Transactional
    public UUID enregistrerDepenseDepuisCircuit(EnregistrerDepenseRegieRequest request) {
        // La ligne choisie à l'étape fait foi : contrôlée de nouveau, elle donne le texte d'imputation.
        regleDepense.exigerImputation(request.getLigneBudgetaireId(), request.getImputationBudgetaire(),
                "imputationBudgetaire", request::setImputationBudgetaire);
        UUID id = UUID.randomUUID();
        Map<String, Object> payload = new HashMap<>(objectMapper.convertValue(request, Map.class));
        payload.remove("motifDoublon");
        creationDepense(payload, id, request.getDateDepense() != null ? request.getDateDepense() : LocalDate.now());
        return id;
    }

    private TresorerieRegieDepenseEntity creationDepense(Map<String, Object> payload, UUID depenseId, LocalDate dateDepense) {
        UUID regieId = UUID.fromString(payload.get("regieId").toString());
        BigDecimal montant = new BigDecimal(payload.get("montantDepenseFcfa").toString());
        // Règles rejouées : le solde a pu baisser, la régie être désactivée pendant l'attente.
        controleCreation.exigerALaCreation(regleDepense, EnregistrerDepenseRegieRequest.builder()
                .regieId(regieId).montantDepenseFcfa(montant).build());
        TresorerieRegieEntity regie = regieRepository.findById(regieId)
                .orElseThrow(() -> new IllegalArgumentException("Régie introuvable: " + regieId));

        String numeroPiece = numeroPiece(regie, (String) payload.get("numeroPiece"));
        String beneficiaire = (String) payload.get("beneficiaire");
        String motif = (String) payload.get("motif");
        String imputation = (String) payload.get("imputationBudgetaire");
        String justificatifRef = (String) payload.get("justificatifRef");

        TresorerieRegieDepenseEntity depense = TresorerieRegieDepenseEntity.builder()
                .id(depenseId)
                .numeroPiece(numeroPiece)
                .regie(regie)
                .dateDepense(dateDepense)
                .beneficiaire(beneficiaire)
                .motif(motif)
                .imputationBudgetaire(imputation)
                .ligneBudgetaireId(payload.get("ligneBudgetaireId") != null
                        ? UUID.fromString(payload.get("ligneBudgetaireId").toString()) : null)
                .montantDepenseFcfa(montant)
                .justificatifRef(justificatifRef != null ? justificatifRef : "Bon de caisse régie")
                .justifie(true)
                .build();

        regie.setSoldeActuelFcfa(regie.getSoldeActuelFcfa().subtract(montant));
        regieRepository.save(regie);

        return depenseRepository.save(depense);
    }

    @Transactional
    public void validateOrRejectDepense(ValidateOrRejectSubmissionInput input) {
        utilsService.hasPermission(Permissions.VALIDATE_DEPENSE_REGIE);
        MakerCheckerOutput checkerOutput = workflowService.findById(input.id(), MakerCheckerEntityName.REGIE_DEPENSE);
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
            log.info("Dépense régie rejetée par Checker {}. Ticket: {}", checkerId, checkerOutput.id());
        } else if (MakerCheckerStatus.ACCEPTED.equals(newStatus)) {
            UUID depenseId = UUID.fromString(checkerOutput.entityPk());
            if (checkerOutput.checkerOperationType() == MakerCheckerOperationType.CREATE) {
                creationDepense(checkerOutput.payload(), depenseId, LocalDate.now());
            }
            workflowService.update(checkerOutput.id(), input.decision(), input.notes(), checkerId.toString());
            log.info("Dépense régie approuvée par Checker {}. Ticket: {}, Dépense PK: {}", checkerId, checkerOutput.id(), depenseId);
        }
    }

    @Transactional(readOnly = true)
    public List<TresorerieRegieApprovisionnementResponse> listerApprovisionnements(UUID regieId) {
        utilsService.hasPermission(Permissions.VIEW_REGIE);
        List<TresorerieRegieApprovisionnementEntity> list = regieId != null
                ? approvRepository.findByRegieIdOrderByDateDemandeDesc(regieId)
                : approvRepository.findAll(Sort.by(Sort.Direction.DESC, "dateDemande"));
        return list.stream().map(TresorerieRegieApprovisionnementResponse::fromEntity).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public Page<TresorerieRegieDepenseResponse> listerDepenses(UUID regieId, Pageable pageable) {
        utilsService.hasPermission(Permissions.VIEW_REGIE);
        Page<TresorerieRegieDepenseEntity> page = regieId != null
                ? depenseRepository.findByRegieId(regieId, pageable)
                : depenseRepository.findAll(pageable);
        return page.map(TresorerieRegieDepenseResponse::fromEntity);
    }
}
