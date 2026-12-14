package com.sodepa.erp.workflow.application;

import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDomaine;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowDefinitionRepository;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.presentation.requests.DemarrerWorkflowMetierRequest;
import com.sodepa.erp.workflow.presentation.requests.TraitTaskWorkflowRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static com.sodepa.erp.utils.Permissions.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Circuits de validation (lot 3). Le catalogue des métiers et des circuits
 * s'ouvrait à toute session, les états ClickHouse à la configuration comme à
 * la supervision, et la décision sur une tâche de révision sans permission.
 * Chaque méthode exige désormais la permission de sa route, avant de toucher
 * aux données (dépôts laissés à {@code null}).
 */
@ExtendWith(MockitoExtension.class)
class WorkflowPermissionsTest {

    @Mock
    private UtilsService utilsService;

    @Mock
    private EmployeRepository employes;

    @Mock
    private WorkflowDefinitionRepository definitions;

    @Mock
    private UserRepository utilisateurs;

    @InjectMocks
    private WorkflowService service;

    @Test
    @DisplayName("sans la permission de la route, chaque méthode refuse avant de toucher aux données")
    void chaqueMethodeRefuseSansSaPermission() {
        UUID id = UUID.randomUUID();
        Map<String, Cas> cas = new LinkedHashMap<>();
        cas.put("métiers", new Cas(() -> service.listerMetiers(), WORKFLOW_CONFIG));
        cas.put("métiers actifs", new Cas(() -> service.listerActiveMetiers(PageRequest.of(0, 20)), WORKFLOW_CONFIG));
        cas.put("circuits", new Cas(() -> service.listerPageDefinitions(PageRequest.of(0, 20), null), WORKFLOW_CIRCUIT_LIRE));
        cas.put("circuits filtrés", new Cas(() -> service.listerPageDefinitions(PageRequest.of(0, 20), true,
                WorkflowDomaine.BUDGET, "x", false), WORKFLOW_CIRCUIT_LIRE));
        cas.put("détail d'un circuit", new Cas(() -> service.getDefinition(id), WORKFLOW_CIRCUIT_LIRE));
        cas.put("compteurs des circuits", new Cas(() -> service.getSyntheseDefinitions(), WORKFLOW_CIRCUIT_LIRE));
        cas.put("activation d'un circuit", new Cas(() -> service.changerStatutDefinition(id, true), WORKFLOW_CIRCUIT_ACTIVER));
        cas.put("duplication d'un circuit", new Cas(() -> service.dupliquerDefinition(id, null), WORKFLOW_CIRCUIT_DUPLIQUER));
        cas.put("essai d'un circuit", new Cas(() -> service.demarrerEssai(id), WORKFLOW_CIRCUIT_TESTER));
        cas.put("données courantes", new Cas(() -> service.getCurrentData(id), WORKFLOW_SUPERVISION));
        cas.put("historique des états", new Cas(() -> service.getStateHistory(id), WORKFLOW_SUPERVISION));
        cas.put("décision", new Cas(() -> service.traiterTache(TraitTaskWorkflowRequest.builder().workflowTaskId(id).build()),
                WORKFLOW_DECISION));
        cas.put("statut d'un métier", new Cas(() -> service.changerStatutMetier(id, true), WORKFLOW_CONFIG));
        cas.put("nouveau circuit", new Cas(() -> service.creerDefinition(null), WORKFLOW_CIRCUIT_CREER));
        cas.put("modification d'un circuit", new Cas(() -> service.modifierDefinition(id, null), WORKFLOW_CIRCUIT_MODIFIER));
        cas.put("statut d'une étape", new Cas(() -> service.changerStatutEtape(id, id, true), WORKFLOW_CIRCUIT_MODIFIER));
        cas.put("statut d'un acteur", new Cas(() -> service.changerStatutActeur(id, id, id, true), WORKFLOW_CIRCUIT_MODIFIER));

        doThrow(new AccesRefuseException("refus")).when(utilsService).hasPermission(any());
        List<String> ecarts = new ArrayList<>();
        cas.forEach((nom, c) -> {
            clearInvocations(utilsService);
            Throwable refus = assertThrows(Throwable.class, c.appel(), nom);
            if (!(refus instanceof AccesRefuseException)) {
                ecarts.add(nom + " : " + refus.getClass().getSimpleName() + " au lieu d'un refus");
                return;
            }
            verify(utilsService).hasPermission(c.permission());
        });
        assertEquals(List.of(), ecarts);
    }

    @Test
    @DisplayName("démarrer une opération : sans substitution, l'initiateur est la personne connectée, pas l'employé de la requête")
    void operationInitieeParLaSession() {
        UUID moi = UUID.randomUUID();
        when(utilsService.getCurrentUserIdOrNull()).thenReturn(moi);
        when(utilsService.getCurrentUserData()).thenReturn(new UserData("moi", "Moi", moi.toString(), Set.of(),
                "moi@sodepa.cm", Set.of(Permissions.WORKFLOW_DECISION), "s", "j", UUID.randomUUID().toString(), Set.of()));
        when(employes.findByUtilisateurId(moi)).thenReturn(Optional.empty());
        DemarrerWorkflowMetierRequest requete = DemarrerWorkflowMetierRequest.builder()
                .codeMetier("RECRUITMENT").employeId(UUID.randomUUID()).build();

        assertThrows(ConflitMetierException.class, () -> service.demarrerWorkflowMetier(requete));
        verify(employes, never()).findById(any());
    }

    @Test
    @DisplayName("initier un circuit exige la permission que sa définition désigne")
    void initiationSousLaPermissionDuCircuit() {
        circuit("WF-RH-RECRUTEMENT", CREATE_EMPLOYE);

        connecte("gestionnaire_rh_drh", Set.of(WORKFLOW_DECISION));
        assertThrows(AccesRefuseException.class, () -> service.verifierEligibiliteMaker("WF-RH-RECRUTEMENT"));

        connecte("gustave.dooh", Set.of(CREATE_EMPLOYE));
        assertDoesNotThrow(() -> service.verifierEligibiliteMaker("WF-RH-RECRUTEMENT"));
    }

    @Test
    @DisplayName("un circuit sans permission initiatrice est ouvert à tout compte actif")
    void circuitOuvertSansPermission() {
        circuit("WF-CONGES", null);
        connecte("agent", Set.of());

        assertDoesNotThrow(() -> service.verifierEligibiliteMaker("WF-CONGES"));
    }

    private void circuit(String code, Permissions permissionInitiatrice) {
        when(definitions.findByCode(code)).thenReturn(Optional.of(WorkflowDefinitionEntity.builder()
                .id(UUID.randomUUID()).code(code).actif(true).permissionInitiatrice(permissionInitiatrice).build()));
    }

    /** Le nom d'utilisateur contenait parfois le rôle attendu : il ne compte plus. */
    private void connecte(String username, Set<Permissions> permissions) {
        UUID id = UUID.randomUUID();
        when(utilsService.getCurrentUserData()).thenReturn(new UserData(username, username, id.toString(), Set.of(),
                username + "@sodepa.cm", permissions, "s", "j", UUID.randomUUID().toString(), Set.of()));
        when(utilisateurs.findById(id)).thenReturn(Optional.of(UtilisateurEntity.builder().id(id).username(username).actif(true).build()));
    }

    private record Cas(Executable appel, Permissions permission) {
    }
}
