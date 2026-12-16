package com.sodepa.erp.workflow.application;

import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.application.handler.WorkflowEntityHandler;
import com.sodepa.erp.workflow.application.handler.WorkflowEntityHandlerRegistry;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowInstanceEntity;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowInstanceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Un circuit n'aboutit que s'il porte une demande en attente, et ne se relance que pour elle. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WorkflowCircuitDemandeTest {

    @Mock private MakerCheckerRequestJpaRepo demandes;
    @Mock private WorkflowEntityHandlerRegistry handlers;
    @Mock private WorkflowInstanceRepository instances;
    @Mock private UserRepository utilisateurs;
    @Mock private UtilsService utilsService;

    @InjectMocks private WorkflowService service;

    private MakerCheckerRequestEntity demande;

    @BeforeEach
    void preparer() {
        demande = new MakerCheckerRequestEntity();
        demande.setId(UUID.randomUUID());
        demande.setEntityName(MakerCheckerEntityName.BANQUE);
        demande.setEntityPk(UUID.randomUUID().toString());
        demande.setMakerId(UUID.randomUUID().toString());
        demande.setStatus(MakerCheckerStatus.PENDING);
        demande.setCheckerOperationType(MakerCheckerOperationType.CREATE);
        demande.setPayload(Map.of("nom", "donnée de la demande"));
        when(handlers.getHandlers(any())).thenReturn(List.of());
    }

    private WorkflowInstanceEntity circuit(String objet) {
        return WorkflowInstanceEntity.builder().id(UUID.randomUUID()).entityName(objet).entityId(demande.getEntityPk()).build();
    }

    private void aboutir(WorkflowInstanceEntity circuit) {
        ReflectionTestUtils.invokeMethod(service, "exigerDemandeDuCircuit", circuit);
    }

    private void enAttente() {
        when(demandes.findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(
                demande.getEntityPk(), MakerCheckerEntityName.BANQUE, MakerCheckerStatus.PENDING)).thenReturn(List.of(demande));
    }

    private String refusRelance() {
        return assertThrows(ConflitMetierException.class, () -> service.relancerCircuit("BANQUE", demande.getEntityPk())).getCode();
    }

    @Test
    @DisplayName("sans demande liée, le circuit d'un objet sous maker-checker n'aboutit pas, quelle que soit la casse du nom")
    void sansDemande() {
        for (String nom : List.of("BANQUE", "banque", " Banque ")) {
            assertEquals("CIRCUIT_SANS_DEMANDE",
                    assertThrows(ConflitMetierException.class, () -> aboutir(circuit(nom))).getCode());
        }
    }

    @Test
    @DisplayName("un objet traité par un handler métier (alias de classe) exige aussi une demande")
    void aliasDeClasse() {
        when(handlers.getHandlers("EmployeEntity")).thenReturn(List.of(mock(WorkflowEntityHandler.class)));
        assertThrows(ConflitMetierException.class, () -> aboutir(circuit("EmployeEntity")));
    }

    @Test
    @DisplayName("une demande déjà tranchée ailleurs ne peut plus être appliquée par son circuit")
    void demandeDejaTranchee() {
        WorkflowInstanceEntity circuit = circuit("BANQUE");
        demande.setStatus(MakerCheckerStatus.REJECTED);
        when(demandes.findByWorkflowInstanceId(circuit.getId())).thenReturn(Optional.of(demande));
        assertThrows(ConflitMetierException.class, () -> aboutir(circuit));
    }

    @Test
    @DisplayName("le circuit d'une demande en attente aboutit, comme celui d'un objet hors maker-checker")
    void casNormaux() {
        WorkflowInstanceEntity circuit = circuit("BANQUE");
        when(demandes.findByWorkflowInstanceId(circuit.getId())).thenReturn(Optional.of(demande));
        assertDoesNotThrow(() -> aboutir(circuit));
        assertDoesNotThrow(() -> aboutir(circuit("FORMATION_PLAN")));
    }

    @Test
    @DisplayName("relancer exige la permission de configuration, vérifiée avant toute lecture")
    void relanceSansPermission() {
        doThrow(new AccesRefuseException("refus")).when(utilsService).hasPermission(Permissions.WORKFLOW_CONFIG);
        assertThrows(AccesRefuseException.class, () -> service.relancerCircuit("BANQUE", demande.getEntityPk()));
        verifyNoInteractions(demandes);
    }

    @Test
    @DisplayName("rien ne se relance sans demande en attente, ou si elle a expiré")
    void relanceSansDemande() {
        assertEquals("RELANCE_SANS_DEMANDE", refusRelance());
        demande.setExpiredAt(Instant.now().minusSeconds(60));
        enAttente();
        assertEquals("RELANCE_SANS_DEMANDE", refusRelance());
    }

    @Test
    @DisplayName("un type d'objet hors maker-checker ne se relance pas")
    void relanceObjetInconnu() {
        assertThrows(RequeteInvalideException.class, () -> service.relancerCircuit("DOCUMENT_GED", demande.getEntityPk()));
    }

    @Test
    @DisplayName("une demande dont le circuit est en cours ne se relance pas")
    void relanceDejaEnCours() {
        WorkflowInstanceEntity circuit = circuit("BANQUE");
        demande.setWorkflowInstanceId(circuit.getId());
        enAttente();
        when(instances.findById(circuit.getId())).thenReturn(Optional.of(circuit));
        assertEquals("CIRCUIT_DEJA_EN_COURS", refusRelance());
    }

    @Test
    @DisplayName("un circuit clos dont la demande attend encore se relance au nom de l'auteur de la demande")
    void relanceAuNomDeLAuteur() {
        WorkflowInstanceEntity clos = circuit("BANQUE");
        clos.setDateCloture(Instant.now());
        demande.setWorkflowInstanceId(clos.getId());
        enAttente();
        when(instances.findById(clos.getId())).thenReturn(Optional.of(clos));

        assertEquals("AUTEUR_INCONNU", refusRelance());
        verify(utilisateurs).findById(UUID.fromString(demande.getMakerId()));
    }
}
