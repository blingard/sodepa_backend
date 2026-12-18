package com.sodepa.erp.workflow.application.creation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.notification.application.NotificationService;
import com.sodepa.erp.share.MinioService;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowInstanceEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowOperationEnAttenteEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowOperationEnAttenteEntity.Nature;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowOperationEnAttenteEntity.Statut;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowOperationEnAttenteRepository;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Fichiers déposés à une saisie de circuit (pièce d'un PV de réception…) : ils
 * quittent MinIO quand le circuit n'aboutit pas (après validation de la
 * décision), et quand la transaction de la saisie est annulée ; jamais quand
 * elle est validée.
 */
class FichiersSaisieCircuitTest {

    private final WorkflowOperationEnAttenteRepository repository = mock(WorkflowOperationEnAttenteRepository.class);
    private final MinioService minio = mock(MinioService.class);

    @SuppressWarnings("unchecked")
    private final OperationsEnAttente operations = new OperationsEnAttente(repository, mock(CatalogueEntitesCircuit.class),
            new ObjectMapper(), mock(Validator.class), minio, mock(NotificationService.class), mock(UserRepository.class),
            mock(ObjectProvider.class), mock(ControleCreation.class));

    @AfterEach
    void nettoyer() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    @DisplayName("circuit rejeté : saisie abandonnée, son fichier quitte MinIO après la validation de la décision")
    void rejetRetireLeFichier() throws Exception {
        WorkflowInstanceEntity instance = WorkflowInstanceEntity.builder().id(UUID.randomUUID()).build();
        String objet = "workflows/" + instance.getId() + "/en-attente/op/fichierPv_1_pv.pdf";
        Map<String, Map<String, Object>> fichiers = new HashMap<>();
        fichiers.put("fichierPv", new HashMap<>(Map.of("objet", objet, "nom", "pv.pdf")));
        WorkflowOperationEnAttenteEntity op = WorkflowOperationEnAttenteEntity.builder().id(UUID.randomUUID())
                .workflowInstance(instance).nature(Nature.CREATION).typeEntite("MARCHE_RECEPTION_PV")
                .statut(Statut.EN_ATTENTE).fichiers(fichiers).build();
        when(repository.findByWorkflowInstanceIdOrderByOrdreEtapeAscDateSaisieAsc(instance.getId())).thenReturn(List.of(op));

        TransactionSynchronizationManager.initSynchronization();
        operations.abandonner(instance);
        assertEquals(Statut.ABANDONNEE, op.getStatut());
        verify(minio, never()).deleteFile(anyString());

        terminer(TransactionSynchronization.STATUS_COMMITTED);
        verify(minio).deleteFile(objet);
    }

    @Test
    @DisplayName("saisie annulée avec sa transaction : le fichier déposé quitte MinIO ; validée : il reste")
    void annulationRetireLeDepot() throws Exception {
        UUID instance = UUID.randomUUID();
        MultipartFile pv = new MockMultipartFile("fichierPv", "pv reception.pdf", "application/pdf", new byte[]{1, 2});

        TransactionSynchronizationManager.initSynchronization();
        Map<String, Map<String, Object>> depose = deposer(instance, Map.of("fichierPv", pv));
        String objet = depose.get("fichierPv").get("objet").toString();
        verify(minio).uploadFile(any(), eq(objet));
        terminer(TransactionSynchronization.STATUS_ROLLED_BACK);
        verify(minio).deleteFile(objet);

        clearInvocations(minio);
        TransactionSynchronizationManager.initSynchronization();
        deposer(instance, Map.of("fichierPv", pv));
        terminer(TransactionSynchronization.STATUS_COMMITTED);
        verify(minio, never()).deleteFile(anyString());
    }

    @SuppressWarnings("unchecked")
    private Map<String, Map<String, Object>> deposer(UUID instance, Map<String, MultipartFile> fichiers) throws Exception {
        Method m = OperationsEnAttente.class.getDeclaredMethod("deposer", UUID.class, UUID.class, Map.class, Map.class);
        m.setAccessible(true);
        return (Map<String, Map<String, Object>>) m.invoke(operations, instance, UUID.randomUUID(), fichiers, null);
    }

    /** Joue la fin de la transaction simulée : validation ou annulation. */
    private static void terminer(int statut) {
        List<TransactionSynchronization> synchros = TransactionSynchronizationManager.getSynchronizations();
        TransactionSynchronizationManager.clearSynchronization();
        for (TransactionSynchronization s : synchros) {
            if (statut == TransactionSynchronization.STATUS_COMMITTED) {
                s.afterCommit();
            }
            s.afterCompletion(statut);
        }
    }
}
