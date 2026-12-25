package com.sodepa.erp.comptabilite.generale.infrastructure.adapter;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.comptabilite.generale.application.inputs.CreateBankInput;
import com.sodepa.erp.comptabilite.generale.application.inputs.UpdateBankInput;
import com.sodepa.erp.comptabilite.generale.application.inputs.ValidateOrRejectSubmissionInput;
import com.sodepa.erp.comptabilite.generale.application.outputs.BankOutput;
import com.sodepa.erp.comptabilite.generale.application.outputs.BankSmartOutput;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.BanqueEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.event.BankEventInput;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.BanqueRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.CompteRepository;
import com.sodepa.erp.share.FileStorageService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.MakerCheckerOutput;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.utils.*;
import com.sodepa.erp.workflow.application.WorkflowService;
import com.sodepa.erp.workflow.application.WorkflowStateService;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowInstanceEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.regles.RegleCreationBanque;
import com.sodepa.erp.share.doublons.GenerateurDeCodes;
import com.sodepa.erp.share.doublons.SignalementDoublon;
import com.sodepa.erp.share.doublons.VerificationCreation;
import com.sodepa.erp.workflow.application.creation.ControleCreation;
import com.sodepa.erp.workflow.presentation.responses.WorkflowCurrentDataResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;
import com.sodepa.erp.utils.Permissions;

/**
 * Service métier gérant le référentiel des banques partenaires.
 *
 * <p><b>Rôle dans le système :</b></p>
 * Permet de définir les banques physiques de l'entreprise et de les lier à leurs comptes de trésorerie généraux.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BankAdapter {
    private static final List<String> BANK_WORKFLOW_ENTITY_NAMES = List.of("BANQUE", "BanqueEntity");

    private final WorkflowService workflowService;
    private final WorkflowStateService workflowStateService;
    private final FileStorageService fileStorageService;
    private final BanqueRepository banqueRepository;
    private final CompteRepository compteRepository;
    private final ObjectMapper objectMapper;
    private final UtilsService utilsService;
    private final ControleCreation controleCreation;
    private final RegleCreationBanque regle;
    private final GenerateurDeCodes codes;
    private final static String FILE_PATH = "/bank/images";
    /** Début de la clé MinIO d'un logo de banque, dans l'URL rangée en base. */
    private final static String CLE_LOGO = "bank/images/";

    private final static int MAX_PAGE_SIZE = 100;

    /**
     * Enregistre une nouvelle banque partenaire dans le système.
     *
     * @param request les données de création de la banque.
     * @throws com.sodepa.erp.share.doublons.CreationContesteeException si le compte est inconnu, ou si une
     *         banque de même nom existe ou attend sa validation et qu'aucun motif ne maintient la création
     */
    @Transactional
    public SubmissionOutput initCreateBank(CreateBankInput request) {
        utilsService.hasPermission(Permissions.INIT_CREATE_BANK);
        SignalementDoublon doublon = controleCreation.exiger(regle, request, request.motifDoublon());
        UUID entityPk = UUID.randomUUID();
        String logoPath = stockerLogo(request.logo());
        Map<String, Object> payload = toPayload(request, entityPk, logoPath, true);
        UUID requestId = workflowService.submitChange(
                MakerCheckerEntityName.BANQUE,
                entityPk.toString(),
                payload, MakerCheckerOperationType.CREATE, null, doublon
        );
        return new SubmissionOutput(requestId, entityPk);
    }

    /**
     * Contrôle une création de banque sans rien écrire : refus et doublons
     * probables, champ par champ, pour le formulaire.
     */
    @Transactional(readOnly = true)
    public VerificationCreation verifierCreation(CreateBankInput request) {
        utilsService.hasPermission(Permissions.INIT_CREATE_BANK);
        return controleCreation.verifier(regle, request);
    }

    /**
     * Crée une banque au terme d'un circuit de validation, qui tient lieu de
     * demande maker-checker : logo stocké comme à la soumission, même écriture
     * qu'à l'acceptation. Les contrôles ont été faits par l'appelant.
     *
     * @param makerId compte qui a saisi la banque
     * @return identifiant de la banque créée
     */
    @Transactional
    public UUID creerDepuisCircuit(CreateBankInput request, UUID makerId) {
        UUID entityPk = UUID.randomUUID();
        String logoPath = stockerLogo(request.logo());
        BankEventInput event = new BankEventInput(entityPk, null, request.name(),
                request.accountAccountingCode(), logoPath, true, makerId != null ? makerId.toString() : null);
        creation(event, entityPk);
        return entityPk;
    }

    /**
     * Récupère une banque par son identifiant unique.
     *
     * @param id l'identifiant de la banque.
     * @return la banque correspondante.
     */
    @Transactional
    public BankOutput getBankById(UUID id) {
        utilsService.hasPermission(Permissions.GET_FULL_BANK_INFO);
        Optional<BanqueEntity> opt = banqueRepository.findById(id);
        Optional<WorkflowInstanceEntity> activeWfOpt = workflowStateService.findActiveInstanceForEntity(BANK_WORKFLOW_ENTITY_NAMES, id);

        if (opt.isPresent()) {
            BanqueEntity b = opt.get();
            if (activeWfOpt.isPresent()) {
                WorkflowInstanceEntity wf = activeWfOpt.get();
                WorkflowCurrentDataResponse current = workflowStateService.getCurrentData(wf);
                Map<String, Object> data = current.getData() != null ? current.getData() : Map.of();
                List<String> attachments = current.getAttachments() == null ? List.of()
                        : current.getAttachments().stream().map(m -> m.get("url") != null ? m.get("url").toString() : m.toString()).toList();
                return new BankOutput(
                        b.getId(),
                        data.get("code") != null ? data.get("code").toString() : b.getCode(),
                        data.get("nom") != null ? data.get("nom").toString() : b.getNom(),
                        data.get("compteComptableCode") != null ? data.get("compteComptableCode").toString() : b.getCompteComptableCode(),
                        data.get("logo") != null ? data.get("logo").toString() : b.getLogo(),
                        data.get("status") != null ? Boolean.parseBoolean(data.get("status").toString()) : b.isStatus(),
                        true,
                        true,
                        wf.getId(),
                        wf.getStatut() != null ? wf.getStatut().name() : null,
                        current.getOperationType() != null ? current.getOperationType() : "UPDATE",
                        attachments
                );
            }
            return new BankOutput(b.getId(), b.getCode(), b.getNom(),
                    b.getCompteComptableCode(), b.getLogo(), b.isStatus());
        }

        if (activeWfOpt.isPresent()) {
            WorkflowInstanceEntity wf = activeWfOpt.get();
            WorkflowCurrentDataResponse current = workflowStateService.getCurrentData(wf);
            Map<String, Object> data = current.getData() != null ? current.getData() : Map.of();
            List<String> attachments = current.getAttachments() == null ? List.of()
                    : current.getAttachments().stream().map(m -> m.get("url") != null ? m.get("url").toString() : m.toString()).toList();
            return new BankOutput(
                    id,
                    data.get("code") != null ? data.get("code").toString() : "",
                    data.get("nom") != null ? data.get("nom").toString() : "",
                    data.get("compteComptableCode") != null ? data.get("compteComptableCode").toString() : "",
                    data.get("logo") != null ? data.get("logo").toString() : "",
                    data.get("status") == null || Boolean.parseBoolean(data.get("status").toString()),
                    true,
                    true,
                    wf.getId(),
                    wf.getStatut() != null ? wf.getStatut().name() : null,
                    current.getOperationType() != null ? current.getOperationType() : "CREATE",
                    attachments
            );
        }

        throw new IllegalArgumentException("Banque introuvable avec l'ID: " + id);
    }

    /**
     * Récupère une banque active par son identifiant unique.
     *
     * @param id l'identifiant de la banque.
     * @return la banque correspondante.
     */
    @Transactional(readOnly = true)
    public BankSmartOutput getActiveBankById(UUID id) {
        utilsService.hasPermission(Permissions.LIST_ALL_BANKS);
        BanqueEntity banqueEntity = banqueRepository.findByIdAndStatusIsTrue(id)
                .orElseThrow(() -> new IllegalArgumentException("Banque introuvable avec l'ID: " + id));

        return new BankSmartOutput(banqueEntity.getId(), banqueEntity.getCode(), banqueEntity.getNom(),
                banqueEntity.getLogo());
    }

    private BanqueEntity getBank(UUID id){
        BanqueEntity banque = getNullableBank(id);
        if(Objects.isNull(banque))
            throw new IllegalArgumentException("Banque introuvable avec l'ID: " + id);
        return banque;
    }

    private BanqueEntity getNullableBank(UUID id){
        return banqueRepository.findById(id).orElse(null);
    }

    /**
     * Met à jour les informations d'une banque existante.
     * @param request les nouvelles données de la banque.
     */
    @Transactional
    public void updateBank(UpdateBankInput request) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_BANK_INFO);
        UUID id = request.id();
        BanqueEntity banque = getBank(id);

        // Validation de l'unicité du code s'il a changé
        if (!banque.getCode().equals(request.code())) {
            throw new IllegalArgumentException("Erreur: vous ne pouvez pas modifier le code d'une banque.");
        }
        if (!banque.getLogo().equals(request.logo())) {
            throw new IllegalArgumentException("Erreur: vous ne pouvez pas modifier le logo depuis ce boutton.");
        }

        Map<String, Object> payload = toPayload(request, id);
        workflowService.submitChange(MakerCheckerEntityName.BANQUE, id.toString(), payload, MakerCheckerOperationType.UPDATE
        );
    }

    /**
     * Met à jour le logo de la banque.
     *
     * @param id l'identifiant de la banque.
     * @param file l'image.
     */
    @Transactional
    public void updateBankImage(UUID id, MultipartFile file) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_BANK_INFO);
        BanqueEntity banque = getBank(id);

        String logoPath = stockerLogo(file);

        UpdateBankInput updateBankInput = new UpdateBankInput(id, banque.getCode(), banque.getNom(), banque.getCompteComptableCode(),
                logoPath, banque.isStatus());

        Map<String, Object> payload = toPayload(updateBankInput, id);
        workflowService.submitChange(MakerCheckerEntityName.BANQUE, id.toString(), payload, MakerCheckerOperationType.UPDATE_IMAGE
        );
    }

    /**
     * Récupère la liste de toutes les banques enregistrées et active.
     *
     * @return la liste des banques.
     */
    @Transactional(readOnly = true)
    public Set<BankSmartOutput> listAllActiveBank() {
        utilsService.hasPermission(Permissions.LIST_ALL_BANKS);
        return banqueRepository.findAllByStatusIsTrueOrderByNomAsc().stream().map(this::map).collect(Collectors.toSet());
    }

    /** Toutes les fiches, page par page. */
    public PageRecord<BankSmartOutput> getBankByPage(Pageable pageable) {
        return getBankByPage(pageable, null);
    }

    /**
     * Récupère la liste de toutes les banques enregistrées par page.
     *
     * @return la liste des banques.
     */
    @Transactional
    public PageRecord<BankSmartOutput> getBankByPage(Pageable pageable, String recherche) {

        utilsService.hasPermission(Permissions.GET_FULL_BANK_INFO);
        if(pageable.getPageSize() > MAX_PAGE_SIZE)
            pageable = PageRequest.of(
                    pageable.getPageNumber(),
                    MAX_PAGE_SIZE,
                    pageable.getSort()
            );
        Page<BanqueEntity> banqueEntityPage = com.sodepa.erp.share.doublons.CleMetier.estVide(recherche)
                ? banqueRepository.findAll(pageable)
                : banqueRepository.rechercher("%" + com.sodepa.erp.share.doublons.CleMetier.normaliser(recherche) + "%",
                        recherche.strip(), pageable);
        Map<UUID, WorkflowInstanceEntity> activeById = workflowStateService.findActiveInstancesByEntityUuid(BANK_WORKFLOW_ENTITY_NAMES);
        Set<UUID> materializedIds = new HashSet<>();
        List<BankSmartOutput> items = new ArrayList<>();

        for (BanqueEntity b : banqueEntityPage.getContent()) {
            materializedIds.add(b.getId());
            WorkflowInstanceEntity wf = activeById.get(b.getId());
            if (wf != null) {
                WorkflowCurrentDataResponse current = workflowStateService.getCachedCurrentData(wf);
                Map<String, Object> data = current.getData() != null ? current.getData() : Map.of();
                List<String> attachments = current.getAttachments() == null ? List.of()
                        : current.getAttachments().stream().map(m -> m.get("url") != null ? m.get("url").toString() : m.toString()).toList();
                items.add(new BankSmartOutput(
                        b.getId(),
                        data.get("code") != null ? data.get("code").toString() : b.getCode(),
                        data.get("nom") != null ? data.get("nom").toString() : b.getNom(),
                        data.get("logo") != null ? data.get("logo").toString() : b.getLogo(),
                        true,
                        true,
                        wf.getId(),
                        wf.getStatut() != null ? wf.getStatut().name() : null,
                        current.getOperationType() != null ? current.getOperationType() : "UPDATE",
                        attachments
                ));
            } else {
                items.add(this.map(b));
            }
        }

        if (pageable.getPageNumber() == 0) {
            for (Map.Entry<UUID, WorkflowInstanceEntity> entry : activeById.entrySet()) {
                if (materializedIds.contains(entry.getKey()) || banqueRepository.existsById(entry.getKey())) {
                    continue;
                }
                WorkflowInstanceEntity wf = entry.getValue();
                WorkflowCurrentDataResponse current = workflowStateService.getCachedCurrentData(wf);
                Map<String, Object> data = current.getData() != null ? current.getData() : Map.of();
                List<String> attachments = current.getAttachments() == null ? List.of()
                        : current.getAttachments().stream().map(m -> m.get("url") != null ? m.get("url").toString() : m.toString()).toList();
                items.add(new BankSmartOutput(
                        entry.getKey(),
                        data.get("code") != null ? data.get("code").toString() : "",
                        data.get("nom") != null ? data.get("nom").toString() : "",
                        data.get("logo") != null ? data.get("logo").toString() : "",
                        true,
                        true,
                        wf.getId(),
                        wf.getStatut() != null ? wf.getStatut().name() : null,
                        current.getOperationType() != null ? current.getOperationType() : "CREATE",
                        attachments
                ));
            }
        }

        boolean paged = banqueEntityPage.getPageable().isPaged();
        return new PageRecord<>(
                items,
                items.isEmpty(),
                banqueEntityPage.isFirst(),
                banqueEntityPage.isLast(),
                banqueEntityPage.getNumber(),
                items.size(),
                PageableRecord.builder()
                        .offset(paged ? banqueEntityPage.getPageable().getOffset() : 0L)
                        .pageNumber(paged ? banqueEntityPage.getPageable().getPageNumber() : 0L)
                        .pageSize(paged ? banqueEntityPage.getPageable().getPageSize() : 0L)
                        .paged(paged)
                        .sort(banqueEntityPage.getPageable().getSort())
                        .unpaged(!paged)
                        .build(),
                banqueEntityPage.getSize(),
                banqueEntityPage.getSort(),
                banqueEntityPage.getTotalElements(),
                banqueEntityPage.getTotalPages()
        );
    }

    /**
     * Valider, Rejeter ou Expirer une demande.
     */
    @Transactional
    public void validateOrReject(ValidateOrRejectSubmissionInput input) {
        MakerCheckerOutput checkerOutput = workflowService.findById(input.id(), MakerCheckerEntityName.BANQUE);
        MakerCheckerStatus currentStatus = checkerOutput.status();
        if (currentStatus != MakerCheckerStatus.PENDING)
            throw new RuntimeException(String.format(
                    "Invalid transition: Cannot transition from %s to %s.", currentStatus, input.decision()));

        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_BANK_INFO);

        UUID checkerId = UUID.fromString(utilsService.getCurrentUser().getUserData().get().userId());

        if (checkerOutput.maker().id().equals(checkerId))
            throw new RuntimeException("A checker cannot vote on their own request.");

        MakerCheckerStatus newStatus;
        if (MakerCheckerStatus.ACCEPTED.equals(input.decision())) {
            newStatus = MakerCheckerStatus.ACCEPTED;
        } else if (MakerCheckerStatus.REJECTED.equals(input.decision())) {
            newStatus = MakerCheckerStatus.REJECTED;
        } else {
            throw new RuntimeException("Invalid decision: " + input.decision());
        }
        try {
            validation(checkerOutput);
        } catch (ConflitMetierException e) {
            // Expirée : son statut est déjà enregistré à part, le logo proposé ne servira plus.
            if ("DEMANDE_EXPIREE".equals(e.getCode())) {
                supprimerLogo(logoPropose(checkerOutput));
            }
            throw e;
        }
        if(MakerCheckerStatus.REJECTED.equals(newStatus)){
            workflowService.update(checkerOutput.id(), newStatus, input.notes(), checkerId.toString());
            supprimerLogoApresValidation(logoPropose(checkerOutput));
        } else if (MakerCheckerStatus.ACCEPTED.equals(newStatus)) {
            UUID bankId = UUID.fromString(checkerOutput.entityPk());
            BankEventInput bankEventInput = objectMapper.convertValue(checkerOutput.payload(), BankEventInput.class);
            if(checkerOutput.checkerOperationType() == MakerCheckerOperationType.CREATE) {
                creation(bankEventInput, bankId);
            }else if(checkerOutput.checkerOperationType() == MakerCheckerOperationType.UPDATE) {
                update(bankEventInput);
            } else if (checkerOutput.checkerOperationType() == MakerCheckerOperationType.UPDATE_IMAGE) {
                String ancien = getBank(bankEventInput.id()).getLogo();
                updateLogo(bankEventInput);
                if (ancien != null && !ancien.equals(bankEventInput.logo())) {
                    supprimerLogoApresValidation(ancien);
                }
            }
            workflowService.update(checkerOutput.id(), input.decision(), input.notes(), checkerId.toString());
        }

    }


    private void validation(MakerCheckerOutput request) {
        workflowService.validate(request.id(), request.createdAt(), request.expiredAt());
        BanqueEntity banqueEntity = getNullableBank(UUID.fromString(request.entityPk()));
        if ((request.checkerOperationType() == MakerCheckerOperationType.CREATE) && (Objects.nonNull(banqueEntity))) {
            throw new RuntimeException("You cannot create a Bank who already exist");
        } else if ((request.checkerOperationType() == MakerCheckerOperationType.UPDATE
                || request.checkerOperationType() == MakerCheckerOperationType.UPDATE_IMAGE)
                && (Objects.isNull(banqueEntity))) {
            throw new RuntimeException("You cannot update a bank who not exist");
        }
    }




    private void update(BankEventInput input) {
        BanqueEntity entity = getBank(input.id());
        entity.setStatus(input.status());
        entity.setCompteComptableCode(input.compteComptableCode());
        entity.setNom(input.nom());
        banqueRepository.save(entity);
        log.info("Processing approved Bank update. PK: {}", input.id());
    }

    private void updateLogo(BankEventInput input) {
        BanqueEntity entity = getBank(input.id());
        entity.setLogo(input.logo());
        banqueRepository.save(entity);
        log.info("Processing approved Bank update Image. PK: {}", input.id());
    }



    private void creation(BankEventInput input, UUID bankId) {
        // Le compte a pu disparaître pendant la validation : le dire, plutôt qu'une banque orpheline.
        controleCreation.exigerALaCreation(regle,
                new CreateBankInput(input.nom(), input.compteComptableCode(), null, null));
        // Le code naît avec la banque : une demande rejetée ne consomme aucun numéro.
        String code = input.code() != null && !input.code().isBlank() ? input.code()
                : codes.attribuer("BQ", "seq_code_banque", banqueRepository::count);
        BanqueEntity entity = BanqueEntity.builder().id(bankId).code(code).nom(input.nom())
                .compteComptableCode(input.compteComptableCode()).logo(input.logo()).status(input.status())
                .build();
        banqueRepository.save(entity);
        log.info("Processing approved Bank creation. PK: {}", bankId);
    }




    /**
     * Dépose le logo dans MinIO, et l'en retire si la transaction est
     * annulée : sinon le fichier restait sans aucune banque pour le porter.
     *
     * @return URL du logo, ou chaîne vide sans fichier
     */
    private String stockerLogo(MultipartFile logo) {
        if (logo == null || logo.isEmpty()) {
            return "";
        }
        String url = fileStorageService.storeFileImage(logo, FILE_PATH);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int statut) {
                    if (statut == STATUS_ROLLED_BACK) {
                        supprimerLogo(url);
                    }
                }
            });
        }
        return url;
    }

    /** Logo apporté par la demande : seules une création et un changement de logo en déposent un. */
    private static String logoPropose(MakerCheckerOutput demande) {
        boolean deposeUnLogo = demande.checkerOperationType() == MakerCheckerOperationType.CREATE
                || demande.checkerOperationType() == MakerCheckerOperationType.UPDATE_IMAGE;
        Object logo = demande.payload() != null ? demande.payload().get("logo") : null;
        return deposeUnLogo && logo != null ? logo.toString() : null;
    }

    /** Supprime le logo une fois la décision validée : annulée, la décision le laisse en place. */
    private void supprimerLogoApresValidation(String url) {
        if (url == null || url.isBlank()) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    supprimerLogo(url);
                }
            });
        } else {
            supprimerLogo(url);
        }
    }

    /**
     * Retire un logo de banque de MinIO. Un échec se journalise sans remonter :
     * l'opération métier est déjà jouée, un fichier en trop ne doit pas l'annuler.
     */
    void supprimerLogo(String url) {
        if (url == null) {
            return;
        }
        int debut = url.indexOf(CLE_LOGO);
        if (debut < 0) {
            return;
        }
        String cle = url.substring(debut);
        try {
            fileStorageService.deleteFile(cle);
        } catch (RuntimeException e) {
            log.warn("Logo de banque {} non supprimé de MinIO : {}", cle, e.getMessage());
        }
    }

    private BankSmartOutput map(BanqueEntity entity){
        return new BankSmartOutput(entity.getId(), entity.getCode(), entity.getNom(), entity.getLogo());
    }

    private Map<String, Object> toPayload(CreateBankInput input, UUID entityPk, String logo, boolean status) {
        BankEventInput event = new BankEventInput(entityPk, null, input.name(), input.accountAccountingCode(),
                logo, status, utilsService.getCurrentUser().getUserData().get().userId());
        return objectMapper.convertValue(event, new TypeReference<>() {});
    }

    private Map<String, Object> toPayload(UpdateBankInput input, UUID entityPk) {
        BankEventInput event = new BankEventInput(entityPk, input.code(), input.name(), input.accountingCode(),
                input.logo(), input.status(), utilsService.getCurrentUser().getUserData().get().userId());
        return objectMapper.convertValue(event, new TypeReference<>() {});
    }
}
