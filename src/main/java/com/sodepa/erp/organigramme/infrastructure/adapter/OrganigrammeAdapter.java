package com.sodepa.erp.organigramme.infrastructure.adapter;

import com.sodepa.erp.organigramme.infrastructure.adapter.regles.RegleCreationAffectation;
import com.sodepa.erp.organigramme.infrastructure.adapter.regles.RegleCreationDelegation;
import com.sodepa.erp.organigramme.infrastructure.adapter.regles.RegleCreationPoste;
import com.sodepa.erp.organigramme.infrastructure.adapter.regles.RegleCreationUnite;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.GenerateurDeCodes;
import com.sodepa.erp.share.doublons.SignalementDoublon;
import com.sodepa.erp.share.doublons.VerificationCreation;
import com.sodepa.erp.workflow.application.creation.ControleCreation;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.audit.application.inputs.MakerCheckerMessageInput;
import com.sodepa.erp.audit.application.usecase.AuditEventPublisher;
import com.sodepa.erp.comptabilite.generale.application.inputs.ValidateOrRejectSubmissionInput;
import com.sodepa.erp.organigramme.application.exceptions.BudgetedHeadcountExceededException;
import com.sodepa.erp.organigramme.application.exceptions.ConflictAffectationException;
import com.sodepa.erp.organigramme.application.exceptions.CyclicDependencyException;
import com.sodepa.erp.organigramme.application.exceptions.OrganigrammeNotFoundException;
import com.sodepa.erp.organigramme.application.exceptions.TypeStructureIncompatibleException;
import com.sodepa.erp.organigramme.application.inputs.*;
import com.sodepa.erp.organigramme.application.outputs.*;
import com.sodepa.erp.organigramme.application.ports.HierarchieResolutionPort;
import com.sodepa.erp.organigramme.application.ports.OrganigrammePort;
import com.sodepa.erp.organigramme.infrastructure.entities.*;
import com.sodepa.erp.organigramme.infrastructure.repo.*;
import com.sodepa.erp.workflow.application.WorkflowService;
import com.sodepa.erp.share.MakerCheckerOutput;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.rh.infrastructure.entities.StatutActivite;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Composant applicatif `OrganigrammeAdapter` du système ERP SODEPA.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class OrganigrammeAdapter implements OrganigrammePort, HierarchieResolutionPort {

    private final UniteOrganisationnelleRepository uniteRepository;
    private final PosteRepository posteRepository;
    private final AffectationPosteRepository affectationRepository;
    private final OrganigrammeVersionRepository versionRepository;
    private final DelegationPouvoirRepository delegationRepository;
    private final UserRepository userRepository;
    private final TypeStructureRepository typeStructureRepository;
    private final ObjectifUniteRepository objectifRepository;
    private final EmployeRepository employeRepository;
    private final WorkflowService workflowService;
    private final UtilsService utilsService;
    private final ObjectMapper objectMapper;
    private final AuditEventPublisher auditEventPublisher;
    private final ControleCreation controleCreation;
    private final GenerateurDeCodes codes;
    private final RegleCreationUnite regleUnite;
    private final RegleCreationPoste reglePoste;
    private final RegleCreationAffectation regleAffectation;
    private final RegleCreationDelegation regleDelegation;

    static final String PREFIXE_CODE_UNITE = "UO";
    static final String SEQUENCE_CODE_UNITE = "seq_code_unite";
    static final String PREFIXE_CODE_POSTE = "PST";
    static final String SEQUENCE_CODE_POSTE = "seq_code_poste";

    /** Charge d'une demande de création : le motif d'un doublon voyage avec la demande, pas dans l'entité. */
    private Map<String, Object> charge(Object input) {
        Map<String, Object> payload = new HashMap<>(objectMapper.convertValue(input, Map.class));
        payload.remove("motifDoublon");
        return payload;
    }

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

    @Override
    @Transactional
    @CacheEvict(value = "organigramme-tree", allEntries = true)
    public UniteOrganisationnelleOutput creerUnite(CreerUniteInput input) {
        utilsService.hasPermission(Permissions.CREATE_UNITE);
        SignalementDoublon doublon = controleCreation.exiger(regleUnite, input, input.motifDoublon());

        UUID id = UUID.randomUUID();
        Map<String, Object> payload = charge(input);
        payload.put("id", id.toString());

        UUID uuid = workflowService.submitChange(
                MakerCheckerEntityName.UNITE_ORGANISATIONNELLE,
                id.toString(),
                payload,
                MakerCheckerOperationType.CREATE,
                null,
                doublon
        );
        log.info("Création unité soumise au Maker-Checker: {} (Ticket: {})", input.intitule(), uuid);

        trackClickHouse(MakerCheckerEntityName.UNITE_ORGANISATIONNELLE.name(), id.toString(), Map.of(
                "action", "SOUMISSION_CREER_UNITE",
                "intitule", String.valueOf(input.intitule()),
                "ticket", uuid != null ? uuid.toString() : "TICKET-AUTO"
        ));

        // Le code, et avec lui le chemin dans l'arbre, est attribué à la création réelle.
        return uniteRepository.findById(id)
                .map(this::mapToUniteOutput)
                .orElseGet(() -> UniteOrganisationnelleOutput.builder()
                        .id(id)
                        .intitule(input.intitule())
                        .typeUnite(input.typeUnite())
                        .localisation(input.localisation())
                        .statut(StatutUnite.ACTIF)
                        .dateCreation(input.dateCreation() != null ? input.dateCreation() : LocalDate.now())
                        .build());
    }

    /** Contrôle une création d'unité sans rien écrire : refus champ par champ, unité de même intitulé. */
    @Override
    @Transactional(readOnly = true)
    public VerificationCreation verifierCreationUnite(CreerUniteInput input) {
        utilsService.hasPermission(Permissions.CREATE_UNITE);
        return controleCreation.verifier(regleUnite, input);
    }

    /**
     * Références d'une création d'unité, chacune sous son champ : unité parente,
     * type de structure. Le doublon relève de la clé de {@link RegleCreationUnite}.
     * N'écrit rien.
     */
    @Transactional(readOnly = true)
    public void controlerCreationUnite(CreerUniteInput input, Constats constats) {
        if (input.parentId() != null && uniteRepository.findById(input.parentId()).isEmpty()) {
            constats.refuser("parentId", "UNITE_PARENTE_INTROUVABLE", "L'unité parente choisie n'existe pas.");
        }
        if (input.typeStructureId() != null && typeStructureRepository.findById(input.typeStructureId()).isEmpty()) {
            constats.refuser("typeStructureId", "TYPE_STRUCTURE_INTROUVABLE", "Le type de structure choisi n'existe pas.");
        }
    }

    /**
     * Crée une unité au terme d'un circuit de validation : même règle qu'à la
     * soumission, même écriture qu'à l'acceptation (chemin dans l'arbre compris).
     *
     * @return identifiant de l'unité créée
     */
    @Transactional
    @CacheEvict(value = "organigramme-tree", allEntries = true)
    public UUID creerUniteDepuisCircuit(CreerUniteInput input) {
        UUID id = UUID.randomUUID();
        UniteOrganisationnelleEntity unite = creationUnite(charge(input), id);
        log.info("Unité créée au terme d'un circuit : {} ({})", unite.getCode(), id);
        return id;
    }

    /**
     * Code {@code UO-AAAA-NNNN} de la séquence, l'année étant celle de la
     * création ; un code déjà pris (saisi avant la génération) est sauté.
     */
    private String nouveauCodeUnite() {
        for (int essai = 0; essai < 1000; essai++) {
            String code = codes.attribuer(PREFIXE_CODE_UNITE, SEQUENCE_CODE_UNITE, uniteRepository::count);
            if (!uniteRepository.existsByCode(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Aucun code d'unité libre : la séquence " + SEQUENCE_CODE_UNITE + " est à recaler.");
    }

    /**
     * Code {@code PST-AAAA-NNNN} de la séquence, l'année étant celle de la
     * création ; un code déjà pris (saisi avant la génération) est sauté.
     */
    private String nouveauCodePoste() {
        for (int essai = 0; essai < 1000; essai++) {
            String code = codes.attribuer(PREFIXE_CODE_POSTE, SEQUENCE_CODE_POSTE, posteRepository::count);
            if (!posteRepository.existsByCodePoste(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Aucun code de poste libre : la séquence " + SEQUENCE_CODE_POSTE + " est à recaler.");
    }

    /** Code saisi par une demande soumise avant l'attribution des codes, s'il est encore libre. */
    private static String codeSaisi(Map<String, Object> payload, String champ, java.util.function.Predicate<String> pris) {
        Object valeur = payload.get(champ);
        return valeur instanceof String s && !s.isBlank() && !pris.test(s.trim()) ? s.trim() : null;
    }

    private UniteOrganisationnelleEntity creationUnite(Map<String, Object> payload, UUID uniteId) {
        Map<String, Object> cleanPayload = new HashMap<>(payload);
        cleanPayload.remove("id");
        CreerUniteInput input = objectMapper.convertValue(cleanPayload, CreerUniteInput.class);
        controleCreation.exigerALaCreation(regleUnite, input);
        String saisi = codeSaisi(cleanPayload, "code", uniteRepository::existsByCode);
        String code = saisi != null ? saisi : nouveauCodeUnite();
        UniteOrganisationnelleEntity parent = null;
        String materializedPath;

        if (input.parentId() != null) {
            parent = uniteRepository.findById(input.parentId())
                    .orElseThrow(() -> new OrganigrammeNotFoundException("Unité parente introuvable : " + input.parentId()));
            materializedPath = parent.getMaterializedPath() + code + "/";
        } else {
            materializedPath = "/" + code + "/";
        }

        TypeStructureEntity typeStructure = null;
        if (input.typeStructureId() != null) {
            typeStructure = typeStructureRepository.findById(input.typeStructureId())
                    .orElseThrow(() -> new OrganigrammeNotFoundException("Type de structure introuvable : " + input.typeStructureId()));
        }

        UniteOrganisationnelleEntity unite = UniteOrganisationnelleEntity.builder()
                .id(uniteId)
                .code(code)
                .intitule(input.intitule())
                .typeUnite(input.typeUnite())
                .typeStructure(typeStructure)
                .parent(parent)
                .materializedPath(materializedPath)
                .localisation(input.localisation())
                .statut(StatutUnite.ACTIF)
                .dateCreation(input.dateCreation() != null ? input.dateCreation() : LocalDate.now())
                .build();

        return uniteRepository.save(unite);
    }

    @Override
    @Transactional
    @CacheEvict(value = "organigramme-tree", allEntries = true)
    public UniteOrganisationnelleOutput deplacerUnite(DeplacerUniteInput input) {
        utilsService.hasPermission(Permissions.UPDATE_UNITE);
        UniteOrganisationnelleEntity unite = uniteRepository.findById(input.uniteId())
                .orElseThrow(() -> new OrganigrammeNotFoundException("Unité introuvable : " + input.uniteId()));

        if (input.nouveauParentId() != null) {
            UniteOrganisationnelleEntity nouveauParent = uniteRepository.findById(input.nouveauParentId())
                    .orElseThrow(() -> new OrganigrammeNotFoundException("Nouveau parent introuvable : " + input.nouveauParentId()));

            if (nouveauParent.getMaterializedPath() != null && unite.getMaterializedPath() != null
                    && nouveauParent.getMaterializedPath().startsWith(unite.getMaterializedPath())) {
                throw new CyclicDependencyException("Dépendance cyclique détectée : le nouveau parent " +
                        nouveauParent.getCode() + " est un descendant de " + unite.getCode());
            }
        }

        Map<String, Object> payload = new HashMap<>(objectMapper.convertValue(input, Map.class));
        UUID uuid = workflowService.submitChange(
                MakerCheckerEntityName.UNITE_ORGANISATIONNELLE,
                input.uniteId().toString(),
                payload,
                MakerCheckerOperationType.UPDATE
        );
        log.info("Déplacement unité soumis au Maker-Checker: {} (Ticket: {})", unite.getCode(), uuid);

        trackClickHouse(MakerCheckerEntityName.UNITE_ORGANISATIONNELLE.name(), input.uniteId().toString(), Map.of(
                "action", "SOUMISSION_DEPLACER_UNITE",
                "code", unite.getCode(),
                "ticket", uuid != null ? uuid.toString() : "TICKET-AUTO"
        ));

        return mapToUniteOutput(uniteRepository.findById(input.uniteId()).orElse(unite));
    }

    private UniteOrganisationnelleEntity applyDeplacerUnite(Map<String, Object> payload, UUID uniteId) {
        DeplacerUniteInput input = objectMapper.convertValue(payload, DeplacerUniteInput.class);
        UniteOrganisationnelleEntity unite = uniteRepository.findById(uniteId)
                .orElseThrow(() -> new OrganigrammeNotFoundException("Unité introuvable : " + uniteId));

        UniteOrganisationnelleEntity nouveauParent = null;
        String newPrefix;

        if (input.nouveauParentId() != null) {
            nouveauParent = uniteRepository.findById(input.nouveauParentId())
                    .orElseThrow(() -> new OrganigrammeNotFoundException("Nouveau parent introuvable : " + input.nouveauParentId()));

            if (nouveauParent.getMaterializedPath().startsWith(unite.getMaterializedPath())) {
                throw new CyclicDependencyException("Dépendance cyclique détectée : le nouveau parent " +
                        nouveauParent.getCode() + " est un descendant de " + unite.getCode());
            }
            newPrefix = nouveauParent.getMaterializedPath() + unite.getCode() + "/";
        } else {
            newPrefix = "/" + unite.getCode() + "/";
        }

        String oldPrefix = unite.getMaterializedPath();
        unite.setParent(nouveauParent);
        unite.setMaterializedPath(newPrefix);
        uniteRepository.save(unite);

        List<UniteOrganisationnelleEntity> descendants = uniteRepository.findDescendantsByPathPrefix(oldPrefix);
        for (UniteOrganisationnelleEntity desc : descendants) {
            if (!desc.getId().equals(unite.getId())) {
                String updatedPath = newPrefix + desc.getMaterializedPath().substring(oldPrefix.length());
                desc.setMaterializedPath(updatedPath);
                uniteRepository.save(desc);
            }
        }

        log.info("Unité {} déplacée avec succès. Nouveau path : {}", unite.getCode(), newPrefix);
        return unite;
    }

    @Override
    @Transactional
    public void validateOrRejectUnite(ValidateOrRejectSubmissionInput input) {
        utilsService.hasPermission(Permissions.VALIDATE_UNITE);
        MakerCheckerOutput checkerOutput = workflowService.findById(input.id(), MakerCheckerEntityName.UNITE_ORGANISATIONNELLE);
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
            log.info("Opération Unité rejetée par Checker {}. Ticket: {}", checkerId, checkerOutput.id());
        } else if (MakerCheckerStatus.ACCEPTED.equals(newStatus)) {
            UUID uniteId = UUID.fromString(checkerOutput.entityPk());
            if (checkerOutput.checkerOperationType() == MakerCheckerOperationType.CREATE) {
                creationUnite(checkerOutput.payload(), uniteId);
            } else if (checkerOutput.checkerOperationType() == MakerCheckerOperationType.UPDATE) {
                applyDeplacerUnite(checkerOutput.payload(), uniteId);
            }
            workflowService.update(checkerOutput.id(), input.decision(), input.notes(), checkerId.toString());
            log.info("Opération Unité approuvée par Checker {}. Ticket: {}, Unité PK: {}", checkerId, checkerOutput.id(), uniteId);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<UniteOrganisationnelleOutput> listerUnites() {
        utilsService.hasPermission(Permissions.GET_ORGANIGRAMME_INFO);
        return uniteRepository.findAll().stream()
                .map(this::mapToUniteOutput)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(value = "organigramme-tree")
    public List<ArborescenceNoeudOutput> getArborescenceComplete() {
        List<UniteOrganisationnelleEntity> racines = uniteRepository.findByParentIsNull();
        return racines.stream()
                .map(this::construireSousArbre)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ArborescenceNoeudOutput getSousArbreUnite(UUID uniteId) {
        utilsService.hasPermission(Permissions.GET_ORGANIGRAMME_INFO);
        UniteOrganisationnelleEntity unite = uniteRepository.findById(uniteId)
                .orElseThrow(() -> new OrganigrammeNotFoundException("Unité introuvable : " + uniteId));
        return construireSousArbre(unite);
    }

    @Override
    @Transactional
    public PosteOutput creerPoste(CreerPosteInput input) {
        utilsService.hasPermission(Permissions.CREATE_POSTE);
        SignalementDoublon doublon = controleCreation.exiger(reglePoste, input, input.motifDoublon());

        UUID id = UUID.randomUUID();
        Map<String, Object> payload = charge(input);
        payload.put("id", id.toString());

        UUID uuid = workflowService.submitChange(
                MakerCheckerEntityName.POSTE,
                id.toString(),
                payload,
                MakerCheckerOperationType.CREATE,
                null,
                doublon
        );
        log.info("Création poste soumise au Maker-Checker: {} (Ticket: {})", input.intitule(), uuid);

        trackClickHouse(MakerCheckerEntityName.POSTE.name(), id.toString(), Map.of(
                "action", "SOUMISSION_CREER_POSTE",
                "intitule", String.valueOf(input.intitule()),
                "ticket", uuid != null ? uuid.toString() : "TICKET-AUTO"
        ));

        // Le code est attribué à la création réelle.
        return posteRepository.findById(id)
                .map(this::mapToPosteOutput)
                .orElseGet(() -> PosteOutput.builder()
                        .id(id)
                        .intitule(input.intitule())
                        .uniteId(input.uniteOrganisationnelleId())
                        .effectifAutorise(input.effectifAutorise() != null ? input.effectifAutorise() : 1)
                        .effectifActuel(0)
                        .categorieConvention(input.categorieConvention())
                        .statut(StatutPoste.OUVERT)
                        .descriptionMission(input.descriptionMission())
                        .permissions(input.permissions() != null ? input.permissions() : Collections.emptySet())
                        .build());
    }

    /** Contrôle une création de poste sans rien écrire : refus champ par champ, poste de même intitulé. */
    @Override
    @Transactional(readOnly = true)
    public VerificationCreation verifierCreationPoste(CreerPosteInput input) {
        utilsService.hasPermission(Permissions.CREATE_POSTE);
        return controleCreation.verifier(reglePoste, input);
    }

    /**
     * Références d'une création de poste, chacune sous son champ : unité
     * existante et active, poste N+1 existant et non supprimé. Le doublon
     * relève de la clé de {@link RegleCreationPoste}. N'écrit rien.
     */
    @Transactional(readOnly = true)
    public void controlerCreationPoste(CreerPosteInput input, Constats constats) {
        if (input.uniteOrganisationnelleId() == null) {
            constats.refuser("uniteOrganisationnelleId", "UNITE_REQUISE", "Choisissez l'unité de rattachement du poste.");
        } else {
            uniteRepository.findById(input.uniteOrganisationnelleId()).ifPresentOrElse(u -> {
                if (u.getStatut() == StatutUnite.INACTIF) {
                    constats.refuser("uniteOrganisationnelleId", "UNITE_INACTIVE",
                            "L'unité « " + u.getIntitule() + " » est inactive : rattachez le poste à une unité en activité.");
                }
            }, () -> constats.refuser("uniteOrganisationnelleId", "UNITE_INTROUVABLE",
                    "L'unité de rattachement choisie n'existe pas."));
        }
        if (input.posteSuperieurId() != null) {
            posteRepository.findById(input.posteSuperieurId()).ifPresentOrElse(p -> {
                if (p.getStatut() == StatutPoste.SUPPRIME) {
                    constats.refuser("posteSuperieurId", "POSTE_SUPERIEUR_SUPPRIME",
                            "Le poste N+1 « " + p.getIntitule() + " » est supprimé.");
                }
            }, () -> constats.refuser("posteSuperieurId", "POSTE_SUPERIEUR_INTROUVABLE",
                    "Le poste N+1 choisi n'existe pas."));
        }
    }

    /**
     * Crée un poste au terme d'un circuit de validation, qui tient lieu de
     * demande maker-checker : même contenu, même écriture qu'à l'acceptation.
     *
     * @return identifiant du poste créé
     */
    @Transactional
    @CacheEvict(value = "organigramme-tree", allEntries = true)
    public UUID creerPosteDepuisCircuit(CreerPosteInput input) {
        UUID id = UUID.randomUUID();
        Map<String, Object> payload = charge(input);
        payload.put("id", id.toString());
        PosteEntity poste = creationPoste(payload, id);
        log.info("Poste créé au terme d'un circuit : {} ({})", poste.getCodePoste(), id);
        return id;
    }

    private PosteEntity creationPoste(Map<String, Object> payload, UUID posteId) {
        Map<String, Object> cleanPayload = new HashMap<>(payload);
        cleanPayload.remove("id");
        String saisi = codeSaisi(cleanPayload, "codePoste", posteRepository::existsByCodePoste);
        cleanPayload.remove("codePoste");
        CreerPosteInput input = objectMapper.convertValue(cleanPayload, CreerPosteInput.class);
        controleCreation.exigerALaCreation(reglePoste, input);
        String code = saisi != null ? saisi : nouveauCodePoste();
        UniteOrganisationnelleEntity unite = uniteRepository.findById(input.uniteOrganisationnelleId())
                .orElseThrow(() -> new OrganigrammeNotFoundException("Unité organisationnelle introuvable : " + input.uniteOrganisationnelleId()));

        PosteEntity posteSuperieur = null;
        if (input.posteSuperieurId() != null) {
            posteSuperieur = posteRepository.findById(input.posteSuperieurId())
                    .orElseThrow(() -> new OrganigrammeNotFoundException("Poste supérieur N+1 introuvable : " + input.posteSuperieurId()));
        }

        PosteEntity poste = PosteEntity.builder()
                .id(posteId)
                .codePoste(code)
                .intitule(input.intitule())
                .uniteOrganisationnelle(unite)
                .posteSuperieur(posteSuperieur)
                .effectifAutorise(input.effectifAutorise() != null && input.effectifAutorise() > 0 ? input.effectifAutorise() : 1)
                .effectifActuel(0)
                .categorieConvention(input.categorieConvention())
                .statut(StatutPoste.OUVERT)
                .descriptionMission(input.descriptionMission())
                .permissions(input.permissions() != null ? input.permissions() : new java.util.HashSet<>())
                .build();

        return posteRepository.save(poste);
    }

    @Override
    @Transactional
    public void validateOrRejectPoste(ValidateOrRejectSubmissionInput input) {
        utilsService.hasPermission(Permissions.VALIDATE_POSTE);
        MakerCheckerOutput checkerOutput = workflowService.findById(input.id(), MakerCheckerEntityName.POSTE);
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
            log.info("Opération Poste rejetée par Checker {}. Ticket: {}", checkerId, checkerOutput.id());
        } else if (MakerCheckerStatus.ACCEPTED.equals(newStatus)) {
            UUID posteId = UUID.fromString(checkerOutput.entityPk());
            if (checkerOutput.checkerOperationType() == MakerCheckerOperationType.CREATE) {
                creationPoste(checkerOutput.payload(), posteId);
            }
            workflowService.update(checkerOutput.id(), input.decision(), input.notes(), checkerId.toString());
            log.info("Opération Poste approuvée par Checker {}. Ticket: {}, Poste PK: {}", checkerId, checkerOutput.id(), posteId);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<PosteOutput> listerPostes(UUID uniteId) {
        utilsService.hasPermission(Permissions.GET_ORGANIGRAMME_INFO);
        List<PosteEntity> postes = (uniteId != null)
                ? posteRepository.findByUniteOrganisationnelleId(uniteId)
                : posteRepository.findAll();

        return postes.stream().map(this::mapToPosteOutput).toList();
    }

    @Override
    @Transactional
    public AffectationOutput affecterCollaborateur(AffecterCollaborateurInput input) {
        utilsService.hasPermission(Permissions.CREATE_AFFECTATION);
        SignalementDoublon doublon = controleCreation.exiger(regleAffectation, input, input.motifDoublon());
        EmployeEntity employe = employeRepository.findById(input.employeId())
                .orElseThrow(() -> new OrganigrammeNotFoundException("Employé introuvable : " + input.employeId()));
        PosteEntity poste = posteRepository.findById(input.posteId())
                .orElseThrow(() -> new OrganigrammeNotFoundException("Poste introuvable : " + input.posteId()));

        UUID id = UUID.randomUUID();
        Map<String, Object> payload = charge(input);
        payload.put("id", id.toString());

        UUID uuid = workflowService.submitChange(
                MakerCheckerEntityName.AFFECTATION_POSTE,
                id.toString(),
                payload,
                MakerCheckerOperationType.CREATE,
                null,
                doublon
        );
        log.info("Affectation soumise au Maker-Checker pour l'employé {} (Ticket: {})", employe.getMatricule(), uuid);

        trackClickHouse(MakerCheckerEntityName.AFFECTATION_POSTE.name(), id.toString(), Map.of(
                "action", "SOUMISSION_AFFECTER_COLLABORATEUR",
                "matricule", employe.getMatricule(),
                "poste", poste.getCodePoste(),
                "ticket", uuid != null ? uuid.toString() : "TICKET-AUTO"
        ));

        return affectationRepository.findById(id)
                .map(this::mapToAffectationOutput)
                .orElseGet(() -> AffectationOutput.builder()
                        .id(id)
                        .employeId(employe.getId())
                        .employeMatricule(employe.getMatricule())
                        .employeNom(employe.getNom() + " " + employe.getPrenom())
                        .utilisateurId(employe.getUtilisateur() != null ? employe.getUtilisateur().getId() : null)
                        .posteId(poste.getId())
                        .posteCode(poste.getCodePoste())
                        .posteIntitule(poste.getIntitule())
                        .uniteId(poste.getUniteOrganisationnelle().getId())
                        .uniteIntitule(poste.getUniteOrganisationnelle().getIntitule())
                        .typeAffectation(input.typeAffectation())
                        .dateDebut(input.dateDebut() != null ? input.dateDebut() : LocalDate.now())
                        .dateFin(input.dateFin())
                        .referenceDecision(input.referenceDecision())
                        .statut(StatutAffectation.ACTIF)
                        .build());
    }

    /** Contrôle une affectation sans rien écrire : refus champ par champ, affectation en cours identique. */
    @Override
    @Transactional(readOnly = true)
    public VerificationCreation verifierCreationAffectation(AffecterCollaborateurInput input) {
        utilsService.hasPermission(Permissions.CREATE_AFFECTATION);
        return controleCreation.verifier(regleAffectation, input);
    }

    /**
     * Règles d'une affectation, chacune sous son champ : employé présent et
     * encore dans les effectifs, poste existant, période cohérente, un seul
     * poste de titulaire, effectif budgété du poste. Le doublon relève de la
     * clé de {@link RegleCreationAffectation}. N'écrit rien.
     */
    @Transactional(readOnly = true)
    public void controlerCreationAffectation(AffecterCollaborateurInput input, Constats constats) {
        EmployeEntity employe = null;
        if (input.employeId() == null) {
            constats.refuser("employeId", "EMPLOYE_REQUIS", "Choisissez l'employé à affecter.");
        } else {
            employe = employeRepository.findById(input.employeId()).orElse(null);
            if (employe == null) {
                constats.refuser("employeId", "EMPLOYE_INTROUVABLE", "L'employé choisi n'existe pas.");
            } else if (employe.getStatutActivite() != null && STATUTS_DE_SORTIE.contains(employe.getStatutActivite())) {
                constats.refuser("employeId", "EMPLOYE_SORTI", "L'employé " + employe.getMatricule()
                        + " est sorti des effectifs : il ne peut plus être affecté.");
                employe = null;
            }
        }
        PosteEntity poste = null;
        if (input.posteId() == null) {
            constats.refuser("posteId", "POSTE_REQUIS", "Choisissez le poste.");
        } else {
            poste = posteRepository.findById(input.posteId()).orElse(null);
            if (poste == null) {
                constats.refuser("posteId", "POSTE_INTROUVABLE", "Le poste choisi n'existe pas.");
            }
        }
        if (input.dateDebut() != null && input.dateFin() != null && input.dateFin().isBefore(input.dateDebut())) {
            constats.refuser("dateFin", "PERIODE_INVALIDE", "La date de fin de l'affectation précède sa date de début.");
        }
        if (input.typeAffectation() != TypeAffectation.TITULAIRE) {
            return;
        }
        if (employe != null) {
            EmployeEntity titulaire = employe;
            affectationRepository.findFirstByEmployeIdAndTypeAffectationAndStatut(
                            employe.getId(), TypeAffectation.TITULAIRE, StatutAffectation.ACTIF)
                    .ifPresent(a -> constats.refuser("employeId", "AFFECTATION_TITULAIRE_EXISTANTE",
                            "L'employé " + titulaire.getMatricule() + " possède déjà une affectation TITULAIRE active"
                                    + " sur le poste " + a.getPoste().getCodePoste() + "."));
        }
        if (poste != null) {
            long actifs = affectationRepository.countByPosteIdAndStatut(poste.getId(), StatutAffectation.ACTIF);
            if (actifs >= poste.getEffectifAutorise()) {
                constats.refuser("posteId", "EFFECTIF_BUDGETE_ATTEINT", "L'effectif budgété autorisé ("
                        + poste.getEffectifAutorise() + ") pour le poste " + poste.getCodePoste() + " est déjà atteint.");
            }
        }
    }

    /**
     * Affecte un employé au terme d'un circuit de validation : mêmes règles
     * qu'à la soumission, même écriture qu'à l'acceptation (effectif du poste,
     * unité de l'employé).
     *
     * @return identifiant de l'affectation créée
     */
    @Transactional
    public UUID affecterDepuisCircuit(AffecterCollaborateurInput input) {
        UUID id = UUID.randomUUID();
        creationAffectation(charge(input), id);
        log.info("Affectation créée au terme d'un circuit : {}", id);
        return id;
    }

    /** Statuts d'un employé sorti des effectifs : il n'occupe plus de poste (RG-HAB-009). */
    private static final Set<StatutActivite> STATUTS_DE_SORTIE =
            EnumSet.of(StatutActivite.RETRAITE, StatutActivite.DEMISSION, StatutActivite.LICENCIE, StatutActivite.DECES);

    /**
     * L'affectation désigne un employé (RG-HAB-004) : un compte hors employé
     * n'a pas de dossier, il ne peut donc pas être affecté (RG-HAB-006). Un
     * employé sorti des effectifs ne l'est plus non plus. Règle rejouée à la
     * validation : l'employé a pu sortir entre-temps.
     */
    private EmployeEntity employeAffectable(UUID employeId) {
        if (employeId == null) {
            throw new RequeteInvalideException("EMPLOYE_REQUIS", "Choisissez l'employé à affecter.");
        }
        EmployeEntity employe = employeRepository.findById(employeId)
                .orElseThrow(() -> new OrganigrammeNotFoundException("Employé introuvable : " + employeId));
        if (employe.getStatutActivite() != null && STATUTS_DE_SORTIE.contains(employe.getStatutActivite())) {
            throw new ConflitMetierException("EMPLOYE_SORTI",
                    "L'employé " + employe.getMatricule() + " est sorti des effectifs : il ne peut plus être affecté.");
        }
        return employe;
    }

    /**
     * Une délégation se fait entre employés (RG-HAB-008) : elle transmet les
     * droits d'un poste, qu'un compte hors employé n'a pas et ne peut pas recevoir.
     */
    private static void exigerDelegationEntreEmployes(UtilisateurEntity delegant, UtilisateurEntity delegataire) {
        if (!delegant.estCompteEmploye() || !delegataire.estCompteEmploye()) {
            throw new ConflitMetierException("DELEGATION_HORS_EMPLOYE", "Une délégation se fait entre employés.");
        }
    }

    static final String TYPE_NON_APPLIQUE = "TYPE_DELEGATION_NON_APPLIQUE";
    static final String PLAFOND_NON_APPLIQUE = "PLAFOND_DELEGATION_NON_APPLIQUE";

    /*
     * Mesure provisoire (#227) : le calcul des droits transmet au délégataire
     * tout le poste du délégant, sans regarder le type ni le plafond. Accepter
     * une délégation « RH congés » ou plafonnée ferait croire à une limite qui
     * n'existe pas : seule la délégation totale, sans plafond, est acceptée
     * jusqu'à US-HAB-003 (#228). Voir controlerCreationDelegation.
     */

    /**
     * La même règle, rejouée à la validation d'une demande soumise avant elle :
     * la demande n'est pas acceptée, le valideur la rejette.
     */
    private static void exigerDelegationTotaleALaValidation(CreerDelegationInput input) {
        if (input.typeDelegation() != TypeDelegation.TOTALE || input.plafondMontant() != null) {
            throw new ConflitMetierException(TYPE_NON_APPLIQUE,
                    "Cette demande porte une délégation limitée (type ou plafond), que l'ERP n'applique pas encore : "
                            + "acceptée, elle transmettrait tous les droits du poste. Rejetez-la et soumettez une "
                            + "délégation totale.");
        }
    }

    /** Type limité ou plafond : enregistré, mais pas appliqué par le calcul des droits. */
    private static boolean limiteNonAppliquee(DelegationPouvoirEntity d) {
        return d.getTypeDelegation() != TypeDelegation.TOTALE || d.getPlafondMontant() != null;
    }

    private AffectationPosteEntity creationAffectation(Map<String, Object> payload, UUID affectationId) {
        Map<String, Object> cleanPayload = new HashMap<>(payload);
        cleanPayload.remove("id");
        AffecterCollaborateurInput input = objectMapper.convertValue(cleanPayload, AffecterCollaborateurInput.class);
        controleCreation.exigerALaCreation(regleAffectation, input);
        EmployeEntity employe = employeAffectable(input.employeId());
        PosteEntity poste = posteRepository.findById(input.posteId())
                .orElseThrow(() -> new OrganigrammeNotFoundException("Poste introuvable : " + input.posteId()));

        AffectationPosteEntity affectation = AffectationPosteEntity.builder()
                .id(affectationId)
                .employe(employe)
                .poste(poste)
                .typeAffectation(input.typeAffectation())
                .dateDebut(input.dateDebut() != null ? input.dateDebut() : LocalDate.now())
                .dateFin(input.dateFin())
                .referenceDecision(input.referenceDecision())
                .statut(StatutAffectation.ACTIF)
                .build();

        affectation = affectationRepository.save(affectation);
        poste.setEffectifActuel((int) affectationRepository.countByPosteIdAndStatut(poste.getId(), StatutAffectation.ACTIF));
        posteRepository.save(poste);
        // L'unité de rattachement suit le poste ; le poste, lui, n'est lu que
        // dans l'affectation (RG-HAB-004).
        employe.setUniteOrganisationnelle(poste.getUniteOrganisationnelle());
        employeRepository.save(employe);
        return affectation;
    }

    @Override
    @Transactional
    public AffectationOutput cloturerAffectation(CloturerAffectationInput input) {
        utilsService.hasPermission(Permissions.UPDATE_AFFECTATION);
        AffectationPosteEntity affectation = affectationRepository.findById(input.affectationId())
                .orElseThrow(() -> new OrganigrammeNotFoundException("Affectation introuvable : " + input.affectationId()));

        Map<String, Object> payload = new HashMap<>(objectMapper.convertValue(input, Map.class));
        UUID uuid = workflowService.submitChange(
                MakerCheckerEntityName.AFFECTATION_POSTE,
                input.affectationId().toString(),
                payload,
                MakerCheckerOperationType.UPDATE
        );
        log.info("Clôture affectation soumise au Maker-Checker: {} (Ticket: {})", input.affectationId(), uuid);

        trackClickHouse(MakerCheckerEntityName.AFFECTATION_POSTE.name(), input.affectationId().toString(), Map.of(
                "action", "SOUMISSION_CLOTURER_AFFECTATION",
                "ticket", uuid != null ? uuid.toString() : "TICKET-AUTO"
        ));

        return mapToAffectationOutput(affectationRepository.findById(input.affectationId()).orElse(affectation));
    }

    private AffectationPosteEntity applyCloturerAffectation(Map<String, Object> payload, UUID affectationId) {
        CloturerAffectationInput input = objectMapper.convertValue(payload, CloturerAffectationInput.class);
        AffectationPosteEntity affectation = affectationRepository.findById(affectationId)
                .orElseThrow(() -> new OrganigrammeNotFoundException("Affectation introuvable : " + affectationId));

        affectation.setStatut(StatutAffectation.CLOTURE);
        affectation.setDateFin(input.dateFin() != null ? input.dateFin() : LocalDate.now());
        affectation.setMotifFin(input.motifFin());
        affectationRepository.save(affectation);

        PosteEntity poste = affectation.getPoste();
        poste.setEffectifActuel((int) affectationRepository.countByPosteIdAndStatut(poste.getId(), StatutAffectation.ACTIF));
        posteRepository.save(poste);
        return affectation;
    }

    @Override
    @Transactional
    public void validateOrRejectAffectation(ValidateOrRejectSubmissionInput input) {
        utilsService.hasPermission(Permissions.VALIDATE_AFFECTATION);
        MakerCheckerOutput checkerOutput = workflowService.findById(input.id(), MakerCheckerEntityName.AFFECTATION_POSTE);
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
            log.info("Opération Affectation rejetée par Checker {}. Ticket: {}", checkerId, checkerOutput.id());
        } else if (MakerCheckerStatus.ACCEPTED.equals(newStatus)) {
            UUID affectationId = UUID.fromString(checkerOutput.entityPk());
            if (checkerOutput.checkerOperationType() == MakerCheckerOperationType.CREATE) {
                creationAffectation(checkerOutput.payload(), affectationId);
            } else if (checkerOutput.checkerOperationType() == MakerCheckerOperationType.UPDATE) {
                applyCloturerAffectation(checkerOutput.payload(), affectationId);
            }
            workflowService.update(checkerOutput.id(), input.decision(), input.notes(), checkerId.toString());
            log.info("Opération Affectation approuvée par Checker {}. Ticket: {}, Affectation PK: {}", checkerId, checkerOutput.id(), affectationId);
        }
    }

    @Override
    @Transactional
    public DelegationOutput creerDelegation(CreerDelegationInput input) {
        utilsService.hasPermission(Permissions.CREATE_DELEGATION);
        SignalementDoublon doublon = controleCreation.exiger(regleDelegation, input, input.motifDoublon());
        UtilisateurEntity delegant = userRepository.findById(input.delegantId())
                .orElseThrow(() -> new OrganigrammeNotFoundException("Délégant introuvable : " + input.delegantId()));
        UtilisateurEntity delegataire = userRepository.findById(input.delegataireId())
                .orElseThrow(() -> new OrganigrammeNotFoundException("Délégataire introuvable : " + input.delegataireId()));

        UUID id = UUID.randomUUID();
        Map<String, Object> payload = charge(input);
        payload.put("id", id.toString());

        UUID uuid = workflowService.submitChange(
                MakerCheckerEntityName.DELEGATION_SIGNATURE,
                id.toString(),
                payload,
                MakerCheckerOperationType.CREATE,
                null,
                doublon
        );
        log.info("Délégation de signature soumise au Maker-Checker: {} vers {} (Ticket: {})",
                delegant.getUsername(), delegataire.getUsername(), uuid);

        trackClickHouse(MakerCheckerEntityName.DELEGATION_SIGNATURE.name(), id.toString(), Map.of(
                "action", "SOUMISSION_CREER_DELEGATION",
                "delegant", delegant.getUsername(),
                "delegataire", delegataire.getUsername(),
                "ticket", uuid != null ? uuid.toString() : "TICKET-AUTO"
        ));

        return delegationRepository.findById(id)
                .map(this::mapToDelegationOutput)
                .orElseGet(() -> DelegationOutput.builder()
                        .id(id)
                        .delegantId(delegant.getId())
                        .delegantNom(delegant.getNom() + " " + delegant.getPrenom())
                        .delegataireId(delegataire.getId())
                        .delegataireNom(delegataire.getNom() + " " + delegataire.getPrenom())
                        .typeDelegation(input.typeDelegation())
                        .plafondMontant(input.plafondMontant())
                        .dateDebut(input.dateDebut())
                        .dateFin(input.dateFin())
                        .statut(StatutDelegation.ACTIVE)
                        .limiteNonAppliquee(false)
                        .build());
    }

    /** Contrôle une délégation sans rien écrire : refus champ par champ, délégation en cours identique. */
    @Override
    @Transactional(readOnly = true)
    public VerificationCreation verifierCreationDelegation(CreerDelegationInput input) {
        utilsService.hasPermission(Permissions.CREATE_DELEGATION);
        return controleCreation.verifier(regleDelegation, input);
    }

    /**
     * Règles d'une délégation, chacune sous son champ : totale et sans plafond,
     * entre deux employés distincts et existants, fin après le début. Le
     * doublon relève de la clé de {@link RegleCreationDelegation}. N'écrit rien.
     */
    @Transactional(readOnly = true)
    public void controlerCreationDelegation(CreerDelegationInput input, Constats constats) {
        if (input.typeDelegation() != TypeDelegation.TOTALE) {
            constats.refuser("typeDelegation", TYPE_NON_APPLIQUE,
                    "Seule la délégation totale est appliquée pour l'instant : le délégataire reçoit tous les droits "
                            + "du poste du délégant. Les délégations limitées (budget, RH, achats) viendront plus tard.");
        }
        if (input.plafondMontant() != null) {
            constats.refuser("plafondMontant", PLAFOND_NON_APPLIQUE,
                    "Le plafond d'une délégation n'est pas encore appliqué : laissez-le vide. "
                            + "Le délégataire reçoit tous les droits du poste du délégant.");
        }
        UtilisateurEntity delegant = compteDeDelegation(input.delegantId(), "delegantId", "délégant", constats);
        UtilisateurEntity delegataire = compteDeDelegation(input.delegataireId(), "delegataireId", "délégataire", constats);
        if (input.delegantId() != null && input.delegantId().equals(input.delegataireId())) {
            constats.refuser("delegataireId", "DELEGATION_A_SOI_MEME",
                    "Le délégant et le délégataire ne peuvent pas être la même personne.");
        }
        if (input.dateDebut() != null && input.dateFin() != null && !input.dateFin().isAfter(input.dateDebut())) {
            constats.refuser("dateFin", "PERIODE_INVALIDE", "La date de fin de la délégation précède sa date de début.");
        }
        if (delegant != null && delegataire != null && !(delegant.estCompteEmploye() && delegataire.estCompteEmploye())) {
            constats.refuser(delegant.estCompteEmploye() ? "delegataireId" : "delegantId", "DELEGATION_HORS_EMPLOYE",
                    "Une délégation se fait entre employés.");
        }
    }

    /** Compte désigné par une délégation, ou {@code null} après un refus sous son champ. */
    private UtilisateurEntity compteDeDelegation(UUID id, String champ, String role, Constats constats) {
        if (id == null) {
            constats.refuser(champ, "COMPTE_REQUIS", "Choisissez le " + role + ".");
            return null;
        }
        UtilisateurEntity compte = userRepository.findById(id).orElse(null);
        if (compte == null) {
            constats.refuser(champ, "COMPTE_INTROUVABLE", "Le " + role + " choisi n'existe pas.");
        }
        return compte;
    }

    /**
     * Crée une délégation au terme d'un circuit de validation : mêmes règles
     * qu'à la soumission, même écriture qu'à l'acceptation.
     *
     * @return identifiant de la délégation créée
     */
    @Transactional
    public UUID creerDelegationDepuisCircuit(CreerDelegationInput input) {
        UUID id = UUID.randomUUID();
        creationDelegation(charge(input), id);
        log.info("Délégation créée au terme d'un circuit : {}", id);
        return id;
    }

    private DelegationPouvoirEntity creationDelegation(Map<String, Object> payload, UUID delegationId) {
        Map<String, Object> cleanPayload = new HashMap<>(payload);
        cleanPayload.remove("id");
        CreerDelegationInput input = objectMapper.convertValue(cleanPayload, CreerDelegationInput.class);
        exigerDelegationTotaleALaValidation(input);
        controleCreation.exigerALaCreation(regleDelegation, input);
        UtilisateurEntity delegant = userRepository.findById(input.delegantId())
                .orElseThrow(() -> new OrganigrammeNotFoundException("Délégant introuvable : " + input.delegantId()));
        UtilisateurEntity delegataire = userRepository.findById(input.delegataireId())
                .orElseThrow(() -> new OrganigrammeNotFoundException("Délégataire introuvable : " + input.delegataireId()));
        exigerDelegationEntreEmployes(delegant, delegataire);

        DelegationPouvoirEntity delegation = DelegationPouvoirEntity.builder()
                .id(delegationId)
                .delegant(delegant)
                .delegataire(delegataire)
                .typeDelegation(input.typeDelegation())
                .plafondMontant(input.plafondMontant())
                .dateDebut(input.dateDebut())
                .dateFin(input.dateFin())
                .statut(StatutDelegation.ACTIVE)
                .build();

        return delegationRepository.save(delegation);
    }

    @Override
    @Transactional
    public void validateOrRejectDelegation(ValidateOrRejectSubmissionInput input) {
        utilsService.hasPermission(Permissions.VALIDATE_DELEGATION);
        MakerCheckerOutput checkerOutput = workflowService.findById(input.id(), MakerCheckerEntityName.DELEGATION_SIGNATURE);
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
            log.info("Opération Délégation rejetée par Checker {}. Ticket: {}", checkerId, checkerOutput.id());
        } else if (MakerCheckerStatus.ACCEPTED.equals(newStatus)) {
            UUID delegationId = UUID.fromString(checkerOutput.entityPk());
            if (checkerOutput.checkerOperationType() == MakerCheckerOperationType.CREATE) {
                creationDelegation(checkerOutput.payload(), delegationId);
            }
            workflowService.update(checkerOutput.id(), input.decision(), input.notes(), checkerId.toString());
            log.info("Opération Délégation approuvée par Checker {}. Ticket: {}, Délégation PK: {}", checkerId, checkerOutput.id(), delegationId);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<DelegationOutput> listerDelegationsActives() {
        utilsService.hasPermission(Permissions.GET_ORGANIGRAMME_INFO);
        return delegationRepository.findAll().stream()
                .filter(d -> d.getStatut() == StatutDelegation.ACTIVE)
                .map(this::mapToDelegationOutput)
                .toList();
    }

    @Override
    @Transactional
    @com.sodepa.erp.workflow.application.operations.SousCircuit(operation = "ORG_CREATION_VERSION",
            libelle = "Création d'une version d'organigramme",
            permission = Permissions.INIT_CREATE_ORGANIGRAMME, decision = Permissions.VALIDATE_OR_REJECT_ORGANIGRAMME,
            creation = com.sodepa.erp.organigramme.infrastructure.adapter.regles.ReglesCreationStructuresOrganigramme.VERSION)
    public OrganigrammeVersionOutput creerVersion(CreerVersionOrganigrammeInput input) {
        utilsService.hasPermission(Permissions.INIT_CREATE_ORGANIGRAMME);
        if (versionRepository.existsByNumeroVersion(input.numeroVersion())) {
            throw new IllegalArgumentException("La version " + input.numeroVersion() + " existe déjà.");
        }

        OrganigrammeVersionEntity version = OrganigrammeVersionEntity.builder()
                .id(UUID.randomUUID())
                .numeroVersion(input.numeroVersion())
                .libelle(input.libelle())
                .description(input.description())
                .dateEffet(input.dateEffet())
                .statut(StatutVersionOrganigramme.BROUILLON)
                .build();

        version = versionRepository.save(version);
        return mapToVersionOutput(version);
    }

    @Override
    @Transactional
    public OrganigrammeVersionOutput activerVersion(UUID versionId) {
        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_ORGANIGRAMME);
        UUID approuvePar = utilsService.getCurrentUserIdOrNull();
        OrganigrammeVersionEntity version = versionRepository.findById(versionId)
                .orElseThrow(() -> new OrganigrammeNotFoundException("Version d'organigramme introuvable : " + versionId));

        // Archiver les anciennes versions en vigueur
        List<OrganigrammeVersionEntity> actives = versionRepository.findByStatut(StatutVersionOrganigramme.EN_VIGUEUR);
        for (OrganigrammeVersionEntity ancienne : actives) {
            ancienne.setStatut(StatutVersionOrganigramme.ARCHIVE);
            versionRepository.save(ancienne);
        }

        version.setStatut(StatutVersionOrganigramme.EN_VIGUEUR);
        version.setApprouvePar(approuvePar);
        version.setDateApprobation(Instant.now());
        version = versionRepository.save(version);

        log.info("Nouvelle version d'organigramme activée : {} par {}", version.getNumeroVersion(), approuvePar);
        return mapToVersionOutput(version);
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrganigrammeVersionOutput> listerVersions() {
        utilsService.hasPermission(Permissions.GET_ORGANIGRAMME_INFO);
        return versionRepository.findAll().stream()
                .map(this::mapToVersionOutput)
                .toList();
    }

    // ==========================================
    // MÉTHODES DE RÉSOLUTION HIÉRARCHIQUE (PORT)
    // ==========================================

    @Override
    @Transactional(readOnly = true)
    public Optional<UtilisateurEntity> getManagerDirect(UUID utilisateurId) {
        List<AffectationPosteEntity> affectations = affectationRepository
                .findByEmployeUtilisateurIdAndStatut(utilisateurId, StatutAffectation.ACTIF);

        if (affectations.isEmpty()) return Optional.empty();

        // Préférer l'affectation titulaire
        AffectationPosteEntity aff = affectations.stream()
                .filter(a -> a.getTypeAffectation() == TypeAffectation.TITULAIRE)
                .findFirst()
                .orElse(affectations.get(0));

        PosteEntity poste = aff.getPoste();
        if (poste.getPosteSuperieur() == null) {
            return Optional.empty(); // Sommet de la hiérarchie
        }

        PosteEntity superieur = poste.getPosteSuperieur();
        List<AffectationPosteEntity> affsSuperieur = affectationRepository
                .findByPosteIdAndStatut(superieur.getId(), StatutAffectation.ACTIF);

        return affsSuperieur.stream()
                .filter(a -> a.getTypeAffectation() == TypeAffectation.TITULAIRE)
                .map(AffectationPosteEntity::compte)
                .findFirst()
                .or(() -> affsSuperieur.stream().map(AffectationPosteEntity::compte).findFirst());
    }

    @Override
    @Transactional(readOnly = true)
    public List<UtilisateurEntity> getChaineHierarchique(UUID utilisateurId, int maxNiveaux) {
        List<UtilisateurEntity> chaine = new ArrayList<>();
        UUID currentUserId = utilisateurId;
        int level = 0;

        while (level < maxNiveaux) {
            Optional<UtilisateurEntity> managerOpt = getManagerDirect(currentUserId);
            if (managerOpt.isEmpty()) break;

            UtilisateurEntity manager = managerOpt.get();
            chaine.add(manager);
            currentUserId = manager.getId();
            level++;
        }
        return chaine;
    }

    @Override
    @Transactional(readOnly = true)
    public ChaineHierarchiqueOutput getChaineHierarchiqueDetaillee(UUID utilisateurId, int maxNiveaux) {
        utilsService.hasPermission(Permissions.GET_ORGANIGRAMME_INFO);
        UtilisateurEntity user = userRepository.findById(utilisateurId)
                .orElseThrow(() -> new OrganigrammeNotFoundException("Utilisateur introuvable : " + utilisateurId));

        List<AffectationPosteEntity> affs = affectationRepository
                .findByEmployeUtilisateurIdAndStatut(utilisateurId, StatutAffectation.ACTIF);

        String posteIntitule = affs.isEmpty() ? "Sans poste" : affs.get(0).getPoste().getIntitule();
        String uniteIntitule = affs.isEmpty() ? "Sans unité" : affs.get(0).getPoste().getUniteOrganisationnelle().getIntitule();

        Optional<UtilisateurEntity> directManagerOpt = getManagerDirect(utilisateurId);
        UUID managerId = directManagerOpt.map(UtilisateurEntity::getId).orElse(null);
        String managerNom = directManagerOpt.map(u -> u.getNom() + " " + u.getPrenom()).orElse("Aucun (Sommet)");
        String managerPoste = directManagerOpt.flatMap(m -> affectationRepository.findByEmployeUtilisateurIdAndStatut(m.getId(), StatutAffectation.ACTIF).stream().findFirst())
                .map(a -> a.getPoste().getIntitule()).orElse("-");

        // Vérification de délégation sur le manager direct
        boolean estEnDelegation = false;
        UUID delegataireId = null;
        String delegataireNom = null;

        if (managerId != null) {
            List<DelegationPouvoirEntity> delegations = delegationRepository.findActiveDelegations(
                    managerId, Instant.now(), TypeDelegation.TOTALE);
            if (!delegations.isEmpty()) {
                estEnDelegation = true;
                UtilisateurEntity del = delegations.get(0).getDelegataire();
                delegataireId = del.getId();
                delegataireNom = del.getNom() + " " + del.getPrenom();
            }
        }

        List<ChaineHierarchiqueOutput.EchelonHierarchiqueOutput> ligne = new ArrayList<>();
        List<UtilisateurEntity> chaineManagers = getChaineHierarchique(utilisateurId, maxNiveaux);

        int niveauIndex = 1;
        for (UtilisateurEntity m : chaineManagers) {
            List<AffectationPosteEntity> mAffs = affectationRepository.findByEmployeUtilisateurIdAndStatut(m.getId(), StatutAffectation.ACTIF);
            PosteEntity p = mAffs.isEmpty() ? null : mAffs.get(0).getPoste();

            ligne.add(ChaineHierarchiqueOutput.EchelonHierarchiqueOutput.builder()
                    .niveau(niveauIndex++)
                    .utilisateurId(m.getId())
                    .nom(m.getNom() + " " + m.getPrenom())
                    .email(m.getEmail())
                    .posteCode(p != null ? p.getCodePoste() : "-")
                    .posteIntitule(p != null ? p.getIntitule() : "-")
                    .uniteCode(p != null ? p.getUniteOrganisationnelle().getCode() : "-")
                    .uniteIntitule(p != null ? p.getUniteOrganisationnelle().getIntitule() : "-")
                    .build());
        }

        return ChaineHierarchiqueOutput.builder()
                .collaborateurId(user.getId())
                .collaborateurNom(user.getNom() + " " + user.getPrenom())
                .posteIntitule(posteIntitule)
                .uniteIntitule(uniteIntitule)
                .managerDirectId(managerId)
                .managerDirectNom(managerNom)
                .managerDirectPoste(managerPoste)
                .estEnDelegation(estEnDelegation)
                .delegataireActuelId(delegataireId)
                .delegataireActuelNom(delegataireNom)
                .ligneHierarchique(ligne)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UtilisateurEntity> getResponsableUnite(UUID uniteId) {
        List<PosteEntity> postes = posteRepository.findByUniteOrganisationnelleId(uniteId);
        // Le responsable est le poste de l'unité qui n'a pas de N+1 au sein de la même unité
        Optional<UtilisateurEntity> fromAff = postes.stream()
                .filter(p -> p.getPosteSuperieur() == null || !p.getPosteSuperieur().getUniteOrganisationnelle().getId().equals(uniteId))
                .flatMap(p -> affectationRepository.findByPosteIdAndStatut(p.getId(), StatutAffectation.ACTIF).stream())
                .filter(a -> a.getTypeAffectation() == TypeAffectation.TITULAIRE)
                .map(AffectationPosteEntity::compte)
                .findFirst();

        return fromAff;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isSuperieurHierarchique(UUID managerId, UUID collaborateurId) {
        List<UtilisateurEntity> chaine = getChaineHierarchique(collaborateurId, 10);
        return chaine.stream().anyMatch(m -> m.getId().equals(managerId));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasAccessToUnite(UUID utilisateurId, UUID uniteId) {
        List<AffectationPosteEntity> affs = affectationRepository.findByEmployeUtilisateurIdAndStatut(utilisateurId, StatutAffectation.ACTIF);
        if (affs.isEmpty()) return false;

        UniteOrganisationnelleEntity targetUnite = uniteRepository.findById(uniteId).orElse(null);
        if (targetUnite == null) return false;

        for (AffectationPosteEntity aff : affs) {
            String userPath = aff.getPoste().getUniteOrganisationnelle().getMaterializedPath();
            // Si le chemin de l'unité de l'utilisateur est un préfixe du chemin de l'unité cible, il a accès
            if (targetUnite.getMaterializedPath().startsWith(userPath)) {
                return true;
            }
        }
        return false;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UtilisateurEntity> resoudreApprobateurActuel(UUID demandeurId, BigDecimal montant, TypeDelegation type) {
        Optional<UtilisateurEntity> managerOpt = getManagerDirect(demandeurId);
        if (managerOpt.isEmpty()) return Optional.empty();

        UtilisateurEntity manager = managerOpt.get();
        List<DelegationPouvoirEntity> delegations = delegationRepository.findActiveDelegations(
                manager.getId(), Instant.now(), type);

        if (!delegations.isEmpty()) {
            for (DelegationPouvoirEntity del : delegations) {
                if (del.getPlafondMontant() == null || montant == null || del.getPlafondMontant().compareTo(montant) >= 0) {
                    log.info("Approbation routée vers le délégataire {} à la place du manager {}",
                            del.getDelegataire().getUsername(), manager.getUsername());
                    return Optional.of(del.getDelegataire());
                }
            }
        }
        return Optional.of(manager);
    }

    // ==========================================
    // TYPES DE STRUCTURES
    // ==========================================
    @Override
    @Transactional
    @CacheEvict(value = "organigramme-tree", allEntries = true)
    @com.sodepa.erp.workflow.application.operations.SousCircuit(operation = "ORG_CREATION_TYPE",
            libelle = "Création d'un type de structure",
            permission = Permissions.INIT_CREATE_ORGANIGRAMME, decision = Permissions.VALIDATE_OR_REJECT_ORGANIGRAMME,
            creation = com.sodepa.erp.organigramme.infrastructure.adapter.regles.ReglesCreationStructuresOrganigramme.TYPE_STRUCTURE)
    public TypeStructureOutput creerTypeStructure(CreerTypeStructureInput input) {
        utilsService.hasPermission(Permissions.INIT_CREATE_ORGANIGRAMME);
        String code = input.code();
        if (code == null || code.trim().isEmpty()) {
            code = genererCodeTypeStructure(input.libelle());
        } else {
            code = code.trim().toUpperCase();
            if (typeStructureRepository.existsByCode(code)) {
                throw new IllegalArgumentException("Un type de structure avec le code " + code + " existe déjà.");
            }
        }

        TypeStructureEntity typeParent = null;
        if (input.typeParentId() != null) {
            typeParent = typeStructureRepository.findById(input.typeParentId())
                    .orElseThrow(() -> new OrganigrammeNotFoundException("Type parent introuvable : " + input.typeParentId()));
        }
        TypeStructureEntity entity = TypeStructureEntity.builder()
                .id(UUID.randomUUID())
                .code(code)
                .libelle(input.libelle())
                .description(input.description())
                .typeParent(typeParent)
                .niveauHierarchique(input.niveauHierarchique() != null ? input.niveauHierarchique() : (typeParent != null ? typeParent.getNiveauHierarchique() + 1 : 1))
                .actif(input.actif() != null ? input.actif() : true)
                .couleur(input.couleur() != null ? input.couleur() : "#4f46e5")
                .icone(input.icone() != null ? input.icone() : "solar:buildings-2-line-duotone")
                .missionsTypes(input.missionsTypes())
                .build();
        entity = typeStructureRepository.save(entity);
        log.info("Type de structure créé avec code auto-généré : {} ({})", entity.getLibelle(), entity.getCode());
        return mapToTypeStructureOutput(entity);
    }

    private String genererCodeTypeStructure(String libelle) {
        if (libelle == null || libelle.isBlank()) {
            libelle = "TYPE";
        }
        String normalized = java.text.Normalizer.normalize(libelle, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        String baseCode = normalized.toUpperCase()
                .replaceAll("[^A-Z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        if (baseCode.isBlank()) {
            baseCode = "TYPE";
        }
        if (baseCode.length() > 40) {
            baseCode = baseCode.substring(0, 40).replaceAll("_+$", "");
        }

        String candidate = baseCode;
        int counter = 1;
        while (typeStructureRepository.existsByCode(candidate)) {
            candidate = baseCode + "_" + counter;
            counter++;
        }
        return candidate;
    }

    @Override
    @Transactional
    @CacheEvict(value = "organigramme-tree", allEntries = true)
    @com.sodepa.erp.workflow.application.operations.SousCircuit(operation = "ORG_MODIFICATION_TYPE",
            libelle = "Modification d'un type de structure",
            permission = Permissions.INIT_UPDATE_ORGANIGRAMME, decision = Permissions.VALIDATE_OR_REJECT_ORGANIGRAMME)
    public TypeStructureOutput modifierTypeStructure(ModifierTypeStructureInput input) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_ORGANIGRAMME);
        TypeStructureEntity entity = typeStructureRepository.findById(input.id())
                .orElseThrow(() -> new OrganigrammeNotFoundException("Type de structure introuvable : " + input.id()));

        TypeStructureEntity typeParent = null;
        if (input.typeParentId() != null) {
            if (input.typeParentId().equals(input.id())) {
                throw new CyclicDependencyException("Un type de structure ne peut pas être son propre parent.");
            }
            typeParent = typeStructureRepository.findById(input.typeParentId())
                    .orElseThrow(() -> new OrganigrammeNotFoundException("Type parent introuvable : " + input.typeParentId()));
        }
        entity.setLibelle(input.libelle());
        entity.setDescription(input.description());
        entity.setTypeParent(typeParent);
        if (input.niveauHierarchique() != null) {
            entity.setNiveauHierarchique(input.niveauHierarchique());
        }
        if (input.actif() != null) {
            entity.setActif(input.actif());
        }
        if (input.couleur() != null) {
            entity.setCouleur(input.couleur());
        }
        if (input.icone() != null) {
            entity.setIcone(input.icone());
        }
        if (input.missionsTypes() != null) {
            entity.setMissionsTypes(input.missionsTypes());
        }
        entity = typeStructureRepository.save(entity);
        log.info("Type de structure mis à jour : {} ({})", entity.getLibelle(), entity.getCode());
        return mapToTypeStructureOutput(entity);
    }

    @Override
    @Transactional
    @CacheEvict(value = "organigramme-tree", allEntries = true)
    @com.sodepa.erp.workflow.application.operations.SousCircuit(operation = "ORG_SUPPRESSION_TYPE",
            libelle = "Suppression d'un type de structure",
            permission = Permissions.INIT_UPDATE_ORGANIGRAMME, decision = Permissions.VALIDATE_OR_REJECT_ORGANIGRAMME, objet = 0)
    public void supprimerTypeStructure(UUID id) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_ORGANIGRAMME);
        TypeStructureEntity entity = typeStructureRepository.findById(id)
                .orElseThrow(() -> new OrganigrammeNotFoundException("Type de structure introuvable : " + id));
        entity.setActif(false);
        typeStructureRepository.save(entity);
        log.info("Type de structure désactivé (soft-delete) : {}", id);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TypeStructureOutput> listerTypesStructures() {
        utilsService.hasPermission(Permissions.GET_ORGANIGRAMME_INFO);
        return typeStructureRepository.findAllByOrderByNiveauHierarchiqueAscLibelleAsc().stream()
                .map(this::mapToTypeStructureOutput)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public TypeStructureOutput getTypeStructure(UUID id) {
        utilsService.hasPermission(Permissions.GET_ORGANIGRAMME_INFO);
        TypeStructureEntity entity = typeStructureRepository.findById(id)
                .orElseThrow(() -> new OrganigrammeNotFoundException("Type de structure introuvable : " + id));
        return mapToTypeStructureOutput(entity);
    }

    // ==========================================
    // OBJECTIFS D'UNITÉS
    // ==========================================
    @Override
    @Transactional
    @CacheEvict(value = "organigramme-tree", allEntries = true)
    @com.sodepa.erp.workflow.application.operations.SousCircuit(operation = "ORG_AJOUT_OBJECTIF",
            libelle = "Ajout d'un objectif d'unité",
            permission = Permissions.MANAGE_OBJECTIF_UNITE, decision = Permissions.VALIDATE_OR_REJECT_ORGANIGRAMME,
            creation = com.sodepa.erp.organigramme.infrastructure.adapter.regles.ReglesCreationStructuresOrganigramme.OBJECTIF)
    public ObjectifUniteOutput ajouterObjectif(CreerObjectifInput input) {
        utilsService.hasPermission(Permissions.MANAGE_OBJECTIF_UNITE);
        UniteOrganisationnelleEntity unite = uniteRepository.findById(input.uniteId())
                .orElseThrow(() -> new OrganigrammeNotFoundException("Unité introuvable : " + input.uniteId()));

        ObjectifUniteEntity objectif = ObjectifUniteEntity.builder()
                .id(UUID.randomUUID())
                .unite(unite)
                .intitule(input.intitule())
                .description(input.description())
                .indicateur(input.indicateur())
                .uniteMesure(input.uniteMesure() != null ? input.uniteMesure() : "UNITES")
                .valeurCible(input.valeurCible())
                .valeurRealisee(input.valeurRealisee() != null ? input.valeurRealisee() : BigDecimal.ZERO)
                .anneeExercice(input.anneeExercice() != null ? input.anneeExercice() : LocalDate.now().getYear())
                .dateEcheance(input.dateEcheance())
                .statut(input.statut() != null ? input.statut() : StatutObjectif.NON_DEMARRE)
                .responsableNom(input.responsableNom())
                .build();

        objectif.recalculerTaux();
        objectif = objectifRepository.save(objectif);
        log.info("Objectif ajouté à l'unité {} : {} (cible : {})", unite.getCode(), objectif.getIntitule(), objectif.getValeurCible());
        return mapToObjectifOutput(objectif);
    }

    @Override
    @Transactional
    @CacheEvict(value = "organigramme-tree", allEntries = true)
    @com.sodepa.erp.workflow.application.operations.SousCircuit(operation = "ORG_REALISE_OBJECTIF",
            libelle = "Mise à jour du réalisé d'un objectif",
            permission = Permissions.MANAGE_OBJECTIF_UNITE, decision = Permissions.VALIDATE_OR_REJECT_ORGANIGRAMME)
    public ObjectifUniteOutput mettreAJourRealiseObjectif(MettreAJourRealiseObjectifInput input) {
        utilsService.hasPermission(Permissions.MANAGE_OBJECTIF_UNITE);
        ObjectifUniteEntity objectif = objectifRepository.findById(input.id())
                .orElseThrow(() -> new OrganigrammeNotFoundException("Objectif introuvable : " + input.id()));
        objectif.setValeurRealisee(input.valeurRealisee());
        objectif.recalculerTaux();
        objectif = objectifRepository.save(objectif);
        log.info("Objectif {} mis à jour : réalisé={}, taux={}%", objectif.getId(), objectif.getValeurRealisee(), objectif.getTauxAtteinte());
        return mapToObjectifOutput(objectif);
    }

    @Override
    @Transactional
    @CacheEvict(value = "organigramme-tree", allEntries = true)
    @com.sodepa.erp.workflow.application.operations.SousCircuit(operation = "ORG_SUPPRESSION_OBJECTIF",
            libelle = "Suppression d'un objectif d'unité",
            permission = Permissions.MANAGE_OBJECTIF_UNITE, decision = Permissions.VALIDATE_OR_REJECT_ORGANIGRAMME, objet = 0)
    public void supprimerObjectif(UUID id) {
        utilsService.hasPermission(Permissions.MANAGE_OBJECTIF_UNITE);
        objectifRepository.deleteById(id);
        log.info("Objectif {} supprimé", id);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ObjectifUniteOutput> listerObjectifsUnite(UUID uniteId, Integer anneeExercice) {
        utilsService.hasPermission(Permissions.GET_ORGANIGRAMME_INFO);
        List<ObjectifUniteEntity> list;
        if (anneeExercice != null) {
            list = objectifRepository.findByUnite_IdAndAnneeExerciceOrderByCreatedAtDesc(uniteId, anneeExercice);
        } else {
            list = objectifRepository.findByUnite_IdOrderByCreatedAtDesc(uniteId);
        }
        return list.stream().map(this::mapToObjectifOutput).toList();
    }

    // ==========================================
    // HELPERS & MAPPERS
    // ==========================================

    private ArborescenceNoeudOutput construireSousArbre(UniteOrganisationnelleEntity unite) {
        List<UniteOrganisationnelleEntity> enfants = uniteRepository.findByParentId(unite.getId());
        List<ArborescenceNoeudOutput> sousNoeuds = enfants.stream()
                .map(this::construireSousArbre)
                .toList();

        List<PosteEntity> postes = posteRepository.findByUniteOrganisationnelleId(unite.getId());
        int totalPostesAutorises = postes.stream().mapToInt(PosteEntity::getEffectifAutorise).sum();
        int totalPostesPourvus = postes.stream().mapToInt(PosteEntity::getEffectifActuel).sum();

        Optional<UtilisateurEntity> resp = getResponsableUnite(unite.getId());
        String respNom = resp.map(u -> u.getNom() + " " + u.getPrenom()).orElse("Non pourvu");
        String respPoste = resp.flatMap(u -> affectationRepository.findByEmployeUtilisateurIdAndStatut(u.getId(), StatutAffectation.ACTIF).stream().findFirst())
                .map(a -> a.getPoste().getIntitule()).orElse("-");

        BigDecimal tauxMoyen = objectifRepository.calculateAverageTauxByUniteId(unite.getId());
        if (tauxMoyen != null) {
            tauxMoyen = tauxMoyen.setScale(1, RoundingMode.HALF_UP);
        } else {
            tauxMoyen = BigDecimal.ZERO;
        }
        int nbObjectifs = (int) objectifRepository.countByUniteId(unite.getId());

        return ArborescenceNoeudOutput.builder()
                .id(unite.getId())
                .code(unite.getCode())
                .intitule(unite.getIntitule())
                .typeUnite(unite.getTypeUnite())
                .typeStructureId(unite.getTypeStructure() != null ? unite.getTypeStructure().getId() : null)
                .typeStructureLibelle(unite.getTypeStructure() != null ? unite.getTypeStructure().getLibelle() : null)
                .typeStructureCode(unite.getTypeStructure() != null ? unite.getTypeStructure().getCode() : null)
                .typeStructureCouleur(unite.getTypeStructure() != null ? unite.getTypeStructure().getCouleur() : null)
                .typeStructureIcone(unite.getTypeStructure() != null ? unite.getTypeStructure().getIcone() : null)
                .materializedPath(unite.getMaterializedPath())
                .localisation(unite.getLocalisation())
                .statut(unite.getStatut())
                .totalPostesAutorises(totalPostesAutorises)
                .totalPostesPourvus(totalPostesPourvus)
                .responsableNom(respNom)
                .responsablePoste(respPoste)
                .tauxMoyenObjectifs(tauxMoyen)
                .nbObjectifs(nbObjectifs)
                .sousUnites(sousNoeuds)
                .build();
    }

    private UniteOrganisationnelleOutput mapToUniteOutput(UniteOrganisationnelleEntity u) {
        int nbEnfants = uniteRepository.findByParentId(u.getId()).size();
        int nbPostes = posteRepository.findByUniteOrganisationnelleId(u.getId()).size();

        BigDecimal tauxMoyen = objectifRepository.calculateAverageTauxByUniteId(u.getId());
        if (tauxMoyen != null) {
            tauxMoyen = tauxMoyen.setScale(1, RoundingMode.HALF_UP);
        } else {
            tauxMoyen = BigDecimal.ZERO;
        }
        int nbObjectifs = (int) objectifRepository.countByUniteId(u.getId());

        return UniteOrganisationnelleOutput.builder()
                .id(u.getId())
                .code(u.getCode())
                .intitule(u.getIntitule())
                .typeUnite(u.getTypeUnite())
                .typeStructureId(u.getTypeStructure() != null ? u.getTypeStructure().getId() : null)
                .typeStructureLibelle(u.getTypeStructure() != null ? u.getTypeStructure().getLibelle() : null)
                .typeStructureCode(u.getTypeStructure() != null ? u.getTypeStructure().getCode() : null)
                .typeStructureCouleur(u.getTypeStructure() != null ? u.getTypeStructure().getCouleur() : null)
                .typeStructureIcone(u.getTypeStructure() != null ? u.getTypeStructure().getIcone() : null)
                .parentId(u.getParent() != null ? u.getParent().getId() : null)
                .parentIntitule(u.getParent() != null ? u.getParent().getIntitule() : null)
                .materializedPath(u.getMaterializedPath())
                .localisation(u.getLocalisation())
                .statut(u.getStatut())
                .dateCreation(u.getDateCreation())
                .dateFermeture(u.getDateFermeture())
                .nbSousUnites(nbEnfants)
                .nbPostes(nbPostes)
                .tauxMoyenObjectifs(tauxMoyen)
                .nbObjectifs(nbObjectifs)
                .build();
    }

    private TypeStructureOutput mapToTypeStructureOutput(TypeStructureEntity t) {
        return TypeStructureOutput.builder()
                .id(t.getId())
                .code(t.getCode())
                .libelle(t.getLibelle())
                .description(t.getDescription())
                .typeParentId(t.getTypeParent() != null ? t.getTypeParent().getId() : null)
                .typeParentLibelle(t.getTypeParent() != null ? t.getTypeParent().getLibelle() : null)
                .niveauHierarchique(t.getNiveauHierarchique())
                .actif(t.getActif())
                .couleur(t.getCouleur())
                .icone(t.getIcone())
                .missionsTypes(t.getMissionsTypes())
                .createdAt(t.getCreatedAt())
                .updatedAt(t.getUpdatedAt())
                .build();
    }

    private ObjectifUniteOutput mapToObjectifOutput(ObjectifUniteEntity o) {
        return ObjectifUniteOutput.builder()
                .id(o.getId())
                .uniteId(o.getUnite().getId())
                .uniteIntitule(o.getUnite().getIntitule())
                .intitule(o.getIntitule())
                .description(o.getDescription())
                .indicateur(o.getIndicateur())
                .uniteMesure(o.getUniteMesure())
                .valeurCible(o.getValeurCible())
                .valeurRealisee(o.getValeurRealisee())
                .tauxAtteinte(o.getTauxAtteinte())
                .anneeExercice(o.getAnneeExercice())
                .dateEcheance(o.getDateEcheance())
                .statut(o.getStatut())
                .responsableNom(o.getResponsableNom())
                .createdAt(o.getCreatedAt())
                .updatedAt(o.getUpdatedAt())
                .build();
    }

    private PosteOutput mapToPosteOutput(PosteEntity p) {
        List<AffectationPosteEntity> affs = affectationRepository
                .findByPosteIdAndStatut(p.getId(), StatutAffectation.ACTIF);

        Optional<AffectationPosteEntity> aff = affs.stream()
                .filter(a -> a.getTypeAffectation() == TypeAffectation.TITULAIRE)
                .findFirst()
                .or(() -> affs.stream().findFirst());

        // Le titulaire est celui de l'affectation, seule source (RG-HAB-004).
        String titulaireNom = aff.map(a -> a.getEmploye().getNom() + " " + a.getEmploye().getPrenom()).orElse(null);
        UUID titulaireId = aff.map(AffectationPosteEntity::compte).map(UtilisateurEntity::getId).orElse(null);

        return PosteOutput.builder()
                .id(p.getId())
                .codePoste(p.getCodePoste())
                .intitule(p.getIntitule())
                .uniteId(p.getUniteOrganisationnelle().getId())
                .uniteIntitule(p.getUniteOrganisationnelle().getIntitule())
                .posteSuperieurId(p.getPosteSuperieur() != null ? p.getPosteSuperieur().getId() : null)
                .posteSuperieurIntitule(p.getPosteSuperieur() != null ? p.getPosteSuperieur().getIntitule() : null)
                .effectifAutorise(p.getEffectifAutorise())
                .effectifActuel(p.getEffectifActuel())
                .categorieConvention(p.getCategorieConvention())
                .statut(p.getStatut())
                .descriptionMission(p.getDescriptionMission())
                .titulaireActuelNom(titulaireNom != null ? titulaireNom : "Poste vacant")
                .titulaireActuelId(titulaireId)
                .permissions(p.getPermissions() != null ? p.getPermissions() : java.util.Collections.emptySet())
                .build();
    }

    private AffectationOutput mapToAffectationOutput(AffectationPosteEntity a) {
        return AffectationOutput.builder()
                .id(a.getId())
                .employeId(a.getEmploye().getId())
                .employeMatricule(a.getEmploye().getMatricule())
                .employeNom(a.getEmploye().getNom() + " " + a.getEmploye().getPrenom())
                .utilisateurId(a.compte() != null ? a.compte().getId() : null)
                .posteId(a.getPoste().getId())
                .posteCode(a.getPoste().getCodePoste())
                .posteIntitule(a.getPoste().getIntitule())
                .uniteId(a.getPoste().getUniteOrganisationnelle().getId())
                .uniteIntitule(a.getPoste().getUniteOrganisationnelle().getIntitule())
                .typeAffectation(a.getTypeAffectation())
                .dateDebut(a.getDateDebut())
                .dateFin(a.getDateFin())
                .referenceDecision(a.getReferenceDecision())
                .motifFin(a.getMotifFin())
                .statut(a.getStatut())
                .build();
    }

    private DelegationOutput mapToDelegationOutput(DelegationPouvoirEntity d) {
        return DelegationOutput.builder()
                .id(d.getId())
                .delegantId(d.getDelegant().getId())
                .delegantNom(d.getDelegant().getNom() + " " + d.getDelegant().getPrenom())
                .delegataireId(d.getDelegataire().getId())
                .delegataireNom(d.getDelegataire().getNom() + " " + d.getDelegataire().getPrenom())
                .typeDelegation(d.getTypeDelegation())
                .plafondMontant(d.getPlafondMontant())
                .dateDebut(d.getDateDebut())
                .dateFin(d.getDateFin())
                .statut(d.getStatut())
                .limiteNonAppliquee(limiteNonAppliquee(d))
                .build();
    }

    private OrganigrammeVersionOutput mapToVersionOutput(OrganigrammeVersionEntity v) {
        return OrganigrammeVersionOutput.builder()
                .id(v.getId())
                .numeroVersion(v.getNumeroVersion())
                .libelle(v.getLibelle())
                .description(v.getDescription())
                .dateEffet(v.getDateEffet())
                .statut(v.getStatut())
                .approuvePar(v.getApprouvePar())
                .dateApprobation(v.getDateApprobation())
                .build();
    }
}
