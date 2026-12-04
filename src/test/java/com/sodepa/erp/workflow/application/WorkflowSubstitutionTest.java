package com.sodepa.erp.workflow.application;

import com.sodepa.erp.organigramme.infrastructure.repo.DelegationPouvoirRepository;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.infrastructure.entities.ActionWorkflowAudit;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDecision;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowEtapeDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowHistoriqueAuditEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowInstanceEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowTaskEntity;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowDefinitionRepository;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowHistoriqueAuditRepository;
import com.sodepa.erp.workflow.presentation.requests.DemarrerWorkflowRequest;
import com.sodepa.erp.workflow.presentation.requests.TraitTaskWorkflowRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Lot 2 du contrôle d'accès : superviser un circuit n'est pas y décider.
 * Décider une tâche assignée à un autre, ou initier un circuit pour son compte,
 * exige {@link Permissions#WORKFLOW_SUBSTITUTION} et laisse une trace
 * {@link ActionWorkflowAudit#SUBSTITUTION} dans l'historique du circuit.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WorkflowSubstitutionTest {

    @Mock private WorkflowHistoriqueAuditRepository historique;
    @Mock private DelegationPouvoirRepository delegations;
    @Mock private WorkflowDefinitionRepository definitions;
    @Mock private UserRepository utilisateurs;
    @Mock private EmployeRepository employes;
    @Mock private UtilsService utilsService;

    @InjectMocks private WorkflowService service;

    private final UUID moi = UUID.randomUUID();
    private UtilisateurEntity assigne;
    private WorkflowInstanceEntity instance;
    private WorkflowTaskEntity tache;

    @BeforeEach
    void preparer() {
        assigne = UtilisateurEntity.builder().id(UUID.randomUUID()).username("desire.wetjeng").actif(true).build();
        UtilisateurEntity initiateur = UtilisateurEntity.builder().id(UUID.randomUUID()).username("paul.initiateur").actif(true).build();
        instance = WorkflowInstanceEntity.builder().id(UUID.randomUUID()).initiateur(initiateur)
                .workflowDefinition(WorkflowDefinitionEntity.builder().id(UUID.randomUUID()).code("WF-BANQUE").build()).build();
        tache = WorkflowTaskEntity.builder().id(UUID.randomUUID()).workflowInstance(instance).assigneUser(assigne)
                .etapeDefinition(WorkflowEtapeDefinitionEntity.builder().codeEtape("VISA_DAF").build())
                .intituleAction("Visa du DAF").build();
    }

    private UserData connecte(UUID id, Permissions... permissions) {
        return new UserData("connecte", "Connecté", id.toString(), Set.of(), "c@sodepa.cm",
                Set.of(permissions), "s", "j", UUID.randomUUID().toString(), Set.of());
    }

    private void decider(UserData userData) {
        TraitTaskWorkflowRequest requete = TraitTaskWorkflowRequest.builder()
                .workflowTaskId(tache.getId()).decision(WorkflowDecision.APPROUVED).build();
        ReflectionTestUtils.invokeMethod(service, "processHumanValidation", tache, requete, userData, null);
    }

    @Nested
    @DisplayName("Décider une tâche")
    class Decider {

        @Test
        @DisplayName("l'assigné décide sans laisser de trace de substitution")
        void assigne() {
            assertDoesNotThrow(() -> decider(connecte(assigne.getId(), Permissions.WORKFLOW_DECISION)));
            verifyNoInteractions(historique);
        }

        @Test
        @DisplayName("la supervision et la configuration ne permettent plus de décider à la place de l'assigné")
        void superviseurRefuse() {
            assertThrows(AccesRefuseException.class, () -> decider(connecte(moi,
                    Permissions.WORKFLOW_SUPERVISION, Permissions.WORKFLOW_CONFIG, Permissions.WORKFLOW_DECISION)));
            verifyNoInteractions(historique);
        }

        @Test
        @DisplayName("la permission de substitution permet de décider, et l'acte est tracé avec l'assigné remplacé")
        void substitutionTracee() {
            assertDoesNotThrow(() -> decider(connecte(moi, Permissions.WORKFLOW_SUBSTITUTION)));

            ArgumentCaptor<WorkflowHistoriqueAuditEntity> trace = ArgumentCaptor.forClass(WorkflowHistoriqueAuditEntity.class);
            verify(historique).save(trace.capture());
            assertEquals(ActionWorkflowAudit.SUBSTITUTION, trace.getValue().getAction());
            assertEquals(moi, trace.getValue().getActeurId());
            assertEquals("VISA_DAF", trace.getValue().getEtapeCode());
            assertSame(instance, trace.getValue().getWorkflowInstance());
            assertTrue(trace.getValue().getCommentaire().contains("desire.wetjeng"), trace.getValue().getCommentaire());
            assertTrue(trace.getValue().getCommentaire().contains("APPROUVED"), trace.getValue().getCommentaire());
        }

        @Test
        @DisplayName("une délégation active passe avant la substitution : pas de trace")
        void delegationAvantSubstitution() {
            var delegation = new com.sodepa.erp.organigramme.infrastructure.entities.DelegationPouvoirEntity();
            delegation.setDelegant(assigne);
            delegation.setDateDebut(java.time.Instant.now().minusSeconds(3600));
            delegation.setDateFin(java.time.Instant.now().plusSeconds(3600));
            tache.setDelegated(true);
            when(delegations.findByDelegataireIdAndStatut(eq(moi), any())).thenReturn(java.util.List.of(delegation));

            assertDoesNotThrow(() -> decider(connecte(moi, Permissions.WORKFLOW_SUBSTITUTION)));
            verifyNoInteractions(historique);
        }

        @Test
        @DisplayName("la substitution ne lève pas les quatre yeux : l'initiateur ne décide pas son propre dossier")
        void initiateurToujoursRefuse() {
            assertThrows(AccesRefuseException.class, () -> decider(connecte(instance.getInitiateur().getId(),
                    Permissions.WORKFLOW_SUBSTITUTION)));
            verifyNoInteractions(historique);
        }
    }

    @Nested
    @DisplayName("Initier un circuit")
    class Initier {

        private final UUID autre = UUID.randomUUID();
        private final RuntimeException arret = new IllegalStateException("arrêt du test : initiateur résolu");

        @BeforeEach
        void circuitOuvert() {
            when(definitions.findByCode("WF-BANQUE")).thenReturn(Optional.of(
                    WorkflowDefinitionEntity.builder().id(UUID.randomUUID()).code("WF-BANQUE").actif(true).build()));
            when(utilsService.getCurrentUserIdOrNull()).thenReturn(moi);
        }

        private DemarrerWorkflowRequest pourLeCompteDe(UUID initiateur) {
            return DemarrerWorkflowRequest.builder().workflowDefinitionCode("WF-BANQUE")
                    .entityName("BANQUE").entityId(UUID.randomUUID().toString()).initiateurId(initiateur).build();
        }

        @Test
        @DisplayName("sans substitution, l'initiateur demandé est ignoré : le circuit est initié au nom de l'appelant")
        void initiateurForce() {
            when(utilsService.getCurrentUserData()).thenReturn(connecte(moi, Permissions.WORKFLOW_SUPERVISION));
            // 1er appel : éligibilité de l'appelant ; 2e : résolution de l'initiateur, interrompue ici.
            when(utilisateurs.findById(moi))
                    .thenReturn(Optional.of(UtilisateurEntity.builder().id(moi).username("moi").actif(true).build()))
                    .thenThrow(arret);

            assertSame(arret, assertThrows(IllegalStateException.class, () -> service.demarrerWorkflow(pourLeCompteDe(autre))));
            verify(utilisateurs, never()).findById(autre);
        }

        @Test
        @DisplayName("avec substitution, le circuit est initié pour le compte de l'autre")
        void initiateurPourAutrui() {
            when(utilsService.getCurrentUserData()).thenReturn(connecte(moi, Permissions.WORKFLOW_SUBSTITUTION));
            when(utilisateurs.findById(moi))
                    .thenReturn(Optional.of(UtilisateurEntity.builder().id(moi).username("moi").actif(true).build()));
            when(utilisateurs.findById(autre)).thenThrow(arret);

            assertSame(arret, assertThrows(IllegalStateException.class, () -> service.demarrerWorkflow(pourLeCompteDe(autre))));
        }
    }
}
