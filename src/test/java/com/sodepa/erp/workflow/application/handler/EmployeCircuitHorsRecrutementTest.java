package com.sodepa.erp.workflow.application.handler;

import com.sodepa.erp.rh.application.RhService;
import com.sodepa.erp.rh.application.RhWorkflowEventListener;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.rh.infrastructure.entities.StatutActivite;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.workflow.application.WorkflowInstanceCompletedEvent;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowInstanceEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Seul un recrutement met l'agent en fonction : aucun autre circuit ne lève une suspension. */
class EmployeCircuitHorsRecrutementTest {

    private final EmployeRepository employes = mock(EmployeRepository.class);
    private final MakerCheckerRequestJpaRepo demandes = mock(MakerCheckerRequestJpaRepo.class);
    private final RhService rh = mock(RhService.class);
    private final EmployeWorkflowEntityHandler handler =
            new EmployeWorkflowEntityHandler(employes, null, null, null, null, demandes);

    private final EmployeEntity agent = new EmployeEntity();
    private final UUID id = UUID.randomUUID();
    private final WorkflowInstanceEntity circuit =
            WorkflowInstanceEntity.builder().id(UUID.randomUUID()).entityName("EMPLOYE").entityId(id.toString()).build();

    private void demande(MakerCheckerOperationType operation) {
        MakerCheckerRequestEntity d = new MakerCheckerRequestEntity();
        d.setEntityName(MakerCheckerEntityName.EMPLOYE);
        d.setCheckerOperationType(operation);
        when(demandes.findByWorkflowInstanceId(circuit.getId())).thenReturn(Optional.of(d));
    }

    private void clore() {
        new RhWorkflowEventListener(rh, demandes).onWorkflowCompleted(new WorkflowInstanceCompletedEvent(
                circuit.getId(), "WF-X", "EMPLOYE", id.toString(), "VISA", UUID.randomUUID(), null));
    }

    private void suspendu() {
        agent.setId(id);
        agent.setMatricule("EMP-1");
        agent.setStatutActivite(StatutActivite.SUSPENDU);
        when(employes.findById(id)).thenReturn(Optional.of(agent));
        when(employes.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    @DisplayName("modifier un agent suspendu ne le remet pas en fonction")
    void modification() {
        suspendu();
        demande(MakerCheckerOperationType.UPDATE);

        handler.onWorkflowCompleted(circuit, Map.of());
        clore();

        assertEquals(StatutActivite.SUSPENDU, agent.getStatutActivite());
        verifyNoInteractions(rh);
    }

    @Test
    @DisplayName("un circuit sans demande ne finalise aucun recrutement")
    void sansDemande() {
        suspendu();
        handler.onWorkflowCompleted(circuit, Map.of());
        clore();

        assertEquals(StatutActivite.SUSPENDU, agent.getStatutActivite());
        verifyNoInteractions(rh);
    }

    @Test
    @DisplayName("un recrutement approuvé est bien finalisé")
    void recrutement() {
        demande(MakerCheckerOperationType.CREATE);
        clore();
        verify(rh).finaliserApprobationRecrutementDg(eq(id), any(), any(), any());
    }
}
