package com.sodepa.erp.comptabilite.generale.infrastructure.adapter;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.comptabilite.generale.application.inputs.CreateCompteInput;
import com.sodepa.erp.comptabilite.generale.application.inputs.UpdateCompteInput;
import com.sodepa.erp.comptabilite.generale.application.inputs.ValidateOrRejectSubmissionInput;
import com.sodepa.erp.comptabilite.generale.application.outputs.CompteOutput;
import com.sodepa.erp.comptabilite.generale.application.outputs.CompteSmartOutput;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.CompteEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.event.CompteEventInput;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.CompteRepository;
import com.sodepa.erp.workflow.application.WorkflowService;
import com.sodepa.erp.share.MakerCheckerOutput;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.utils.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;
import com.sodepa.erp.utils.Permissions;

/**
 * Service métier gérant le référentiel des comptes.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CompteAdapter {
    private final WorkflowService workflowService;
    private final CompteRepository compteRepository;
    private final ObjectMapper objectMapper;
    private final UtilsService utilsService;
    private final com.sodepa.erp.workflow.application.creation.ControleCreation controleCreation;
    private final com.sodepa.erp.comptabilite.generale.infrastructure.adapter.regles.RegleCreationCompte regle;

    private final static int MAX_PAGE_SIZE = 100;

    /**
     * Initie la création d'un compte comptable.
     *
     * @param request les données du compte
     */
    @Transactional
    public void initCreateCompte(CreateCompteInput request) {
        utilsService.hasPermission(Permissions.INIT_CREATE_COMPTE);
        // Un numéro de compte n'existe qu'une fois, en base comme en attente : aucun motif ne le force.
        com.sodepa.erp.share.doublons.SignalementDoublon doublon = controleCreation.exiger(regle, request, null);
        UUID entityPk = UUID.randomUUID();
        Map<String, Object> payload = toPayload(request, entityPk, Boolean.TRUE.equals(request.isAuxiliaire()));
        workflowService.submitChange(
                MakerCheckerEntityName.COMPTE,
                entityPk.toString(),
                payload, MakerCheckerOperationType.CREATE, null, doublon
        );
    }

    /** Contrôle une création de compte sans rien écrire : numéro libre, compte parent existant. */
    @Transactional(readOnly = true)
    public com.sodepa.erp.share.doublons.VerificationCreation verifierCreation(CreateCompteInput request) {
        utilsService.hasPermission(Permissions.INIT_CREATE_COMPTE);
        return controleCreation.verifier(regle, request);
    }

    /**
     * Crée un compte au terme d'un circuit de validation, qui tient lieu de
     * demande maker-checker : même contenu, même écriture qu'à l'acceptation.
     * Les contrôles ont été faits par l'appelant.
     *
     * @param makerId compte utilisateur qui a saisi le compte comptable
     * @return identifiant du compte créé
     */
    @Transactional
    public UUID creerDepuisCircuit(CreateCompteInput request, UUID makerId) {
        UUID entityPk = UUID.randomUUID();
        CompteEventInput event = new CompteEventInput(
                entityPk,
                request.code(),
                request.intitule(),
                request.parentCode(),
                request.niveau(),
                request.typeAnalytique(),
                request.nature(),
                Boolean.TRUE.equals(request.isAuxiliaire()),
                makerId != null ? makerId.toString() : null
        );
        creation(event, entityPk);
        return entityPk;
    }

    /**
     * Récupère un compte par son identifiant.
     *
     * @param id identifiant
     * @return compte
     */
    @Transactional(readOnly = true)
    public CompteOutput getCompteById(UUID id) {
        utilsService.hasPermission(Permissions.GET_FULL_COMPTE_INFO);
        CompteEntity entity = compteRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Compte introuvable avec l'ID: " + id));

        return CompteOutput.builder()
                .id(entity.getId())
                .code(entity.getCode())
                .intitule(entity.getIntitule())
                .parentCode(entity.getParentCode())
                .niveau(entity.getNiveau())
                .typeAnalytique(entity.getTypeAnalytique())
                .nature(entity.getNature())
                .isAuxiliaire(entity.getIsAuxiliaire())
                .build();
    }

    /**
     * Récupère un compte actif par son identifiant.
     *
     * @param id identifiant
     * @return compte
     */
    @Transactional(readOnly = true)
    public CompteSmartOutput getActiveCompteById(UUID id) {
        utilsService.hasPermission(Permissions.LIST_ALL_COMPTE);
        CompteEntity entity = compteRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Compte introuvable avec l'ID: " + id));

        return map(entity);
    }

    /**
     * Initie la mise à jour d'un compte.
     *
     * @param request données
     */
    @Transactional
    public void updateCompte(UpdateCompteInput request) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_COMPTE);
        UUID id = request.id();
        CompteEntity entity = compteRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Compte introuvable avec l'ID: " + id));

        if (!entity.getCode().equals(request.code())) {
            throw new IllegalArgumentException("Erreur: vous ne pouvez pas modifier le code d'un compte.");
        }

        Map<String, Object> payload = toPayload(request, id);
        workflowService.submitChange(
                MakerCheckerEntityName.COMPTE,
                id.toString(),
                payload,
                MakerCheckerOperationType.UPDATE
        );
    }

    /**
     * Liste tous les comptes.
     *
     * @return liste des comptes
     */
    @Transactional(readOnly = true)
    public List<CompteSmartOutput> listAllComptes() {
        utilsService.hasPermission(Permissions.LIST_ALL_COMPTE);
        return compteRepository.findAll().stream().map(this::map).collect(Collectors.toList());
    }

    /** Toutes les fiches, page par page. */
    public PageRecord<CompteSmartOutput> getComptesByPage(Pageable pageable) {
        return getComptesByPage(pageable, null);
    }

    /**
     * Récupère la liste des comptes par page.
     *
     * @param pageable pagination
     * @return page de comptes
     */
    @Transactional(readOnly = true)
    public PageRecord<CompteSmartOutput> getComptesByPage(Pageable pageable, String recherche) {
        utilsService.hasPermission(Permissions.GET_FULL_COMPTE_INFO);
        if (pageable.getPageSize() > MAX_PAGE_SIZE) {
            pageable = PageRequest.of(pageable.getPageNumber(), MAX_PAGE_SIZE, pageable.getSort());
        }
        try {
            Page<CompteEntity> page = com.sodepa.erp.share.doublons.CleMetier.estVide(recherche)
                ? compteRepository.findAll(pageable)
                : compteRepository.rechercher("%" + com.sodepa.erp.share.doublons.CleMetier.normaliser(recherche) + "%",
                        recherche.strip(), pageable);
            boolean paged = page.getPageable().isPaged();
            return new PageRecord<>(
                    page.getContent().stream().map(this::map).toList(),
                    page.isEmpty(),
                    page.isFirst(),
                    page.isLast(),
                    page.getNumber(),
                    page.getNumberOfElements(),
                    PageableRecord.builder()
                            .offset(paged ? page.getPageable().getOffset() : 0L)
                            .pageNumber(paged ? page.getPageable().getPageNumber() : 0L)
                            .pageSize(paged ? page.getPageable().getPageSize() : 0L)
                            .paged(paged)
                            .sort(page.getPageable().getSort())
                            .unpaged(!paged)
                            .build(),
                    page.getSize(),
                    page.getSort(),
                    page.getTotalElements(),
                    page.getTotalPages()
            );
        }catch (Exception ex){
            ex.printStackTrace();
            throw new RuntimeException(ex);
        }

    }

    /**
     * Supprime un compte.
     *
     * @param id identifiant
     */
    @Transactional
    @com.sodepa.erp.workflow.application.operations.SousCircuit(operation = "CPT_SUPPRESSION_COMPTE",
            libelle = "Suppression d'un compte du plan comptable",
            permission = Permissions.INIT_UPDATE_COMPTE, decision = Permissions.VALIDATE_OR_REJECT_COMPTE, objet = 0)
    public void deleteCompte(UUID id) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_COMPTE);
        CompteEntity entity = compteRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Compte introuvable avec l'ID: " + id));
        compteRepository.delete(entity);
    }

    /**
     * Valider ou Rejeter une demande.
     *
     * @param input données
     */
    @Transactional
    public void validateOrReject(ValidateOrRejectSubmissionInput input) {
        MakerCheckerOutput checkerOutput = workflowService.findById(input.id(), MakerCheckerEntityName.COMPTE);
        MakerCheckerStatus currentStatus = checkerOutput.status();
        if (currentStatus != MakerCheckerStatus.PENDING) {
            throw new RuntimeException(String.format("Invalid transition: Cannot transition from %s to %s.", currentStatus, input.decision()));
        }

        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_COMPTE);
        UUID checkerId = UUID.fromString(utilsService.getCurrentUser().getUserData().get().userId());

        if (checkerOutput.maker().id().equals(checkerId)) {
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

        validation(checkerOutput);

        if (MakerCheckerStatus.REJECTED.equals(newStatus)) {
            workflowService.update(checkerOutput.id(), newStatus, input.notes(), checkerId.toString());
        } else if (MakerCheckerStatus.ACCEPTED.equals(newStatus)) {
            UUID compteId = UUID.fromString(checkerOutput.entityPk());
            CompteEventInput eventInput = objectMapper.convertValue(checkerOutput.payload(), CompteEventInput.class);
            if (checkerOutput.checkerOperationType() == MakerCheckerOperationType.CREATE) {
                creation(eventInput, compteId);
            } else if (checkerOutput.checkerOperationType() == MakerCheckerOperationType.UPDATE) {
                update(eventInput);
            }
            workflowService.update(checkerOutput.id(), newStatus, input.notes(), checkerId.toString());
        }
    }

    private void validation(MakerCheckerOutput request) {
        workflowService.validate(request.id(), request.createdAt(), request.expiredAt());
        Optional<CompteEntity> entityOpt = compteRepository.findById(UUID.fromString(request.entityPk()));
        if (request.checkerOperationType() == MakerCheckerOperationType.CREATE && entityOpt.isPresent()) {
            throw new RuntimeException("You cannot create a Compte that already exists");
        } else if (request.checkerOperationType() == MakerCheckerOperationType.UPDATE && entityOpt.isEmpty()) {
            throw new RuntimeException("You cannot update a Compte that does not exist");
        }
    }

    private void creation(CompteEventInput input, UUID id) {
        controleCreation.exigerALaCreation(regle, CreateCompteInput.builder().code(input.code())
                .intitule(input.intitule()).parentCode(input.parentCode()).niveau(input.niveau()).build());
        CompteEntity entity = CompteEntity.builder()
                .id(id)
                .code(input.code())
                .intitule(input.intitule())
                .parentCode(input.parentCode())
                .niveau(input.niveau())
                .typeAnalytique(input.typeAnalytique())
                .nature(input.nature())
                .isAuxiliaire(input.isAuxiliaire())
                .build();
        compteRepository.save(entity);
        log.info("Processing approved Compte creation. PK: {}", id);
    }

    private void update(CompteEventInput input) {
        CompteEntity entity = compteRepository.findById(input.id())
                .orElseThrow(() -> new IllegalArgumentException("Compte introuvable avec l'ID: " + input.id()));
        entity.setIntitule(input.intitule());
        entity.setParentCode(input.parentCode());
        entity.setNiveau(input.niveau());
        entity.setTypeAnalytique(input.typeAnalytique());
        entity.setNature(input.nature());
        entity.setIsAuxiliaire(input.isAuxiliaire());
        compteRepository.save(entity);
        log.info("Processing approved Compte update. PK: {}", input.id());
    }

    private CompteSmartOutput map(CompteEntity entity) {
        return CompteSmartOutput.builder()
                .id(entity.getId())
                .code(entity.getCode())
                .intitule(entity.getIntitule())
                .build();
    }

    private Map<String, Object> toPayload(CreateCompteInput input, UUID entityPk, boolean isAuxiliaire) {
        CompteEventInput event = new CompteEventInput(
                entityPk,
                input.code(),
                input.intitule(),
                input.parentCode(),
                input.niveau(),
                input.typeAnalytique(),
                input.nature(),
                isAuxiliaire,
                utilsService.getCurrentUser().getUserData().get().userId()
        );
        return objectMapper.convertValue(event, new TypeReference<>() {});
    }

    private Map<String, Object> toPayload(UpdateCompteInput input, UUID entityPk) {
        CompteEventInput event = new CompteEventInput(
                entityPk,
                input.code(),
                input.intitule(),
                input.parentCode(),
                input.niveau(),
                input.typeAnalytique(),
                input.nature(),
                Boolean.TRUE.equals(input.isAuxiliaire()),
                utilsService.getCurrentUser().getUserData().get().userId()
        );
        return objectMapper.convertValue(event, new TypeReference<>() {});
    }
}
