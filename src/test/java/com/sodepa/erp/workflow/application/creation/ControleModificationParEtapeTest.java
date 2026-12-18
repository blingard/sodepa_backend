package com.sodepa.erp.workflow.application.creation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.achats.infrastructure.entities.ExpressionBesoinEntity;
import com.sodepa.erp.budgetaire.ligne.application.LignesImputables;
import com.sodepa.erp.notification.application.NotificationService;
import com.sodepa.erp.share.MinioService;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.CreationContesteeException;
import com.sodepa.erp.share.doublons.VerificationCreation;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowEtapeDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowInstanceEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowOperationEnAttenteEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowTaskEntity;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowOperationEnAttenteRepository;
import jakarta.validation.Validator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Une étape qui modifie l'entité du circuit passe par les règles du module
 * ({@link CreateurEntite#controlerModification}) dès la saisie : l'imputation
 * d'une expression de besoin est contrôlée et son texte recalculé, un refus
 * empêche d'enregistrer la saisie.
 */
class ControleModificationParEtapeTest {

    private final WorkflowOperationEnAttenteRepository repository = mock(WorkflowOperationEnAttenteRepository.class);
    private final CatalogueEntitesCircuit catalogue = mock(CatalogueEntitesCircuit.class);
    @SuppressWarnings("unchecked")
    private final CreateurEntite<Object> createur = mock(CreateurEntite.class);

    @SuppressWarnings("unchecked")
    private final OperationsEnAttente operations = new OperationsEnAttente(repository, catalogue, new ObjectMapper(),
            mock(Validator.class), mock(MinioService.class), mock(NotificationService.class), mock(UserRepository.class),
            mock(ObjectProvider.class), mock(ControleCreation.class));

    private final UUID ligne = UUID.randomUUID();

    ControleModificationParEtapeTest() {
        when(catalogue.classeJpa("EXPRESSION_BESOIN")).thenReturn(Optional.of(ExpressionBesoinEntity.class));
        when(catalogue.createur("EXPRESSION_BESOIN")).thenReturn(Optional.of(createur));
    }

    @Test
    @DisplayName("saisie d'une modification : champs passés au module, texte réécrit enregistré avec la saisie")
    @SuppressWarnings("unchecked")
    void texteRecalcule() {
        doAnswer(inv -> {
            ((Map<String, Object>) inv.getArgument(0)).put("ligneBudgetaireImputation", "P01 × NAT");
            return null;
        }).when(createur).controlerModification(any());

        Map<String, Object> reste = operations.enregistrerModifications(tache(),
                new LinkedHashMap<>(Map.of("ligneBudgetaireId", ligne.toString(), "avisDaf", "ok")), UUID.randomUUID(), "Valideur");

        assertThat(reste).containsOnlyKeys("avisDaf");
        ArgumentCaptor<WorkflowOperationEnAttenteEntity> op = ArgumentCaptor.forClass(WorkflowOperationEnAttenteEntity.class);
        verify(repository).save(op.capture());
        assertThat(op.getValue().getDonnees()).containsEntry("ligneBudgetaireId", ligne.toString())
                .containsEntry("ligneBudgetaireImputation", "P01 × NAT");
    }

    @Test
    @DisplayName("saisie d'une modification refusée par le module : rien n'est enregistré")
    void refusDuModule() {
        doThrow(new CreationContesteeException(new VerificationCreation(new Constats()
                .refuser("ligneBudgetaireId", LignesImputables.INTROUVABLE, "Ligne close.").liste())))
                .when(createur).controlerModification(any());

        assertThatThrownBy(() -> operations.enregistrerModifications(tache(),
                new LinkedHashMap<>(Map.of("ligneBudgetaireId", ligne.toString())), UUID.randomUUID(), "Valideur"))
                .isInstanceOf(CreationContesteeException.class);
        verify(repository, never()).save(any());
    }

    private static WorkflowTaskEntity tache() {
        WorkflowInstanceEntity instance = WorkflowInstanceEntity.builder().id(UUID.randomUUID())
                .entityName("EXPRESSION_BESOIN").entityId(UUID.randomUUID().toString()).build();
        WorkflowEtapeDefinitionEntity etape = WorkflowEtapeDefinitionEntity.builder().id(UUID.randomUUID()).ordre(2).build();
        return WorkflowTaskEntity.builder().id(UUID.randomUUID()).workflowInstance(instance).etapeDefinition(etape).build();
    }
}
