package com.sodepa.erp.workflow.application.gouvernance;

import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.application.WorkflowService;
import com.sodepa.erp.workflow.application.operations.SousCircuit;
import com.sodepa.erp.workflow.presentation.responses.WorkflowDefinitionResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Ce qui touche un circuit en service passe lui-même par un circuit : sa
 * mise en service, sa mise hors service, et toute modification tant qu'il
 * est en service. Les brouillons se créent, se modifient et s'essaient
 * directement.
 *
 * <p>Chaque action est une opération sous circuit ({@link SousCircuit}) :
 * demandée depuis un écran, elle part en validation (202) ; approuvée, le
 * moteur l'exécute au nom de son auteur. Elle garde la version du circuit
 * vue à la demande : si le circuit a changé depuis, l'approbation est
 * refusée.</p>
 *
 * <p>Tant qu'une demande attend, le circuit est verrouillé : ni
 * modification, ni autre demande. Le verrou tombe à la décision, au rejet ou
 * à l'expiration de la demande.</p>
 */
@Service
@RequiredArgsConstructor
public class GouvernanceCircuits {

    public static final String ACTIVER = "CIRCUIT_ACTIVER";
    public static final String DESACTIVER = "CIRCUIT_DESACTIVER";
    public static final String MODIFIER = "CIRCUIT_MODIFIER";
    /** Création d'un circuit : sous circuit, hors l'administrateur système tant qu'aucun circuit dédié n'est en service. */
    public static final String CREER = "CIRCUIT_CREER";
    public static final String DUPLIQUER = "CIRCUIT_DUPLIQUER";

    /** Les opérations de gouvernance, dans l'ordre où elles se présentent. */
    public static final List<String> OPERATIONS = List.of(ACTIVER, DESACTIVER, MODIFIER);

    /** Demande qui attend sur un circuit, telle que l'écran la signale. */
    public record DemandeEnAttente(UUID demandeId, String operation, UUID instanceId, Instant soumiseLe) {
    }

    private final MakerCheckerRequestJpaRepo demandes;

    /** Le moteur appelle ce service, et ce service applique par le moteur : dépendance circulaire, résolue tard. */
    @Autowired
    @Lazy
    private WorkflowService workflows;

    @SousCircuit(operation = ACTIVER, libelle = "Mettre un circuit de validation en service",
            permission = Permissions.WORKFLOW_CIRCUIT_ACTIVER, decision = Permissions.WORKFLOW_CIRCUIT_ACTIVER, objet = 0)
    public WorkflowDefinitionResponse mettreEnService(UUID circuitId, Integer version) {
        return workflows.appliquerStatutDefinition(circuitId, version, true);
    }

    @SousCircuit(operation = DESACTIVER, libelle = "Mettre un circuit de validation hors service",
            permission = Permissions.WORKFLOW_CIRCUIT_ACTIVER, decision = Permissions.WORKFLOW_CIRCUIT_ACTIVER, objet = 0)
    public WorkflowDefinitionResponse mettreHorsService(UUID circuitId, Integer version) {
        return workflows.appliquerStatutDefinition(circuitId, version, false);
    }

    @SousCircuit(operation = MODIFIER, libelle = "Modifier un circuit de validation en service",
            permission = Permissions.WORKFLOW_CIRCUIT_MODIFIER, decision = Permissions.WORKFLOW_CIRCUIT_MODIFIER, objet = 0)
    public WorkflowDefinitionResponse modifierEnService(UUID circuitId, Integer version, ModificationCircuit modification) {
        return workflows.appliquerModificationEnService(circuitId, version, modification);
    }

    @SousCircuit(operation = CREER, libelle = "Créer un circuit de validation",
            permission = Permissions.WORKFLOW_CIRCUIT_CREER, decision = Permissions.WORKFLOW_CIRCUIT_CREER,
            creation = ReglesCreationCircuit.TYPE)
    public WorkflowDefinitionResponse creer(com.sodepa.erp.workflow.presentation.requests.CreerWorkflowDefinitionRequest request) {
        return workflows.appliquerCreationDefinition(request);
    }

    @SousCircuit(operation = DUPLIQUER, libelle = "Dupliquer un circuit de validation",
            permission = Permissions.WORKFLOW_CIRCUIT_DUPLIQUER, decision = Permissions.WORKFLOW_CIRCUIT_DUPLIQUER,
            creation = ReglesCreationCircuit.TYPE)
    public WorkflowDefinitionResponse dupliquer(DuplicationCircuit duplication) {
        return workflows.appliquerDuplication(duplication.circuitId(), duplication.intitule());
    }

    /** Clé de la demande d'une action sur un circuit, comme l'opération sous circuit la forme. */
    public static String cle(String operation, UUID circuitId) {
        return operation + ":" + circuitId;
    }

    /** Circuit visé par une clé de demande, si elle est celle d'une action de gouvernance. */
    public static Optional<UUID> circuitDeLaCle(String cle) {
        if (cle == null) {
            return Optional.empty();
        }
        for (String op : OPERATIONS) {
            if (cle.startsWith(op + ":")) {
                try {
                    return Optional.of(UUID.fromString(cle.substring(op.length() + 1)));
                } catch (IllegalArgumentException e) {
                    return Optional.empty();
                }
            }
        }
        return Optional.empty();
    }

    public Optional<DemandeEnAttente> demandeEnAttente(UUID circuitId) {
        return Optional.ofNullable(demandesEnAttente(List.of(circuitId)).get(circuitId));
    }

    /** Demande en attente de chacun de ces circuits ; ceux sans demande n'y figurent pas. */
    public Map<UUID, DemandeEnAttente> demandesEnAttente(Collection<UUID> circuits) {
        Map<UUID, DemandeEnAttente> resultat = new LinkedHashMap<>();
        if (circuits == null || circuits.isEmpty()) {
            return resultat;
        }
        List<String> cles = new ArrayList<>();
        for (UUID id : circuits) {
            OPERATIONS.forEach(op -> cles.add(cle(op, id)));
        }
        Instant maintenant = Instant.now();
        demandes.findByEntityNameAndStatusAndEntityPkIn(MakerCheckerEntityName.OPERATION, MakerCheckerStatus.PENDING, cles)
                .stream()
                .filter(d -> d.getExpiredAt() == null || d.getExpiredAt().isAfter(maintenant))
                .sorted(Comparator.comparing(MakerCheckerRequestEntity::getCreatedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .forEach(d -> circuitDeLaCle(d.getEntityPk()).ifPresent(id -> resultat.putIfAbsent(id,
                        new DemandeEnAttente(d.getId(), d.getEntityPk().substring(0, d.getEntityPk().indexOf(':')),
                                d.getWorkflowInstanceId(), d.getCreatedAt()))));
        return resultat;
    }
}
