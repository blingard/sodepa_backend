package com.sodepa.erp.workflow.application.creation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.notification.application.NotificationService;
import com.sodepa.erp.share.MinioService;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowEtapeDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowInstanceEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowOperationEnAttenteEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowTaskEntity;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowOperationEnAttenteRepository;
import com.sodepa.erp.workflow.presentation.responses.ChampModifiableResponse;
import com.sodepa.erp.workflow.presentation.responses.ChampModifiableResponse.TypeChamp;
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
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Un champ simple qui désigne une entité ({@link ReferenceCircuit}) se modifie
 * à une étape comme une référence : proposé comme {@code REFERENCE} avec un
 * libellé sans « ID », et refusé à la saisie s'il ne désigne rien.
 */
class ReferenceModifieeParEtapeTest {

    private static final String UNITE = "UNITE_ORGANISATIONNELLE";

    private final WorkflowOperationEnAttenteRepository repository = mock(WorkflowOperationEnAttenteRepository.class);
    private final CatalogueEntitesCircuit catalogue = mock(CatalogueEntitesCircuit.class);
    private final FournisseurReferences unites = mock(FournisseurReferences.class,
            org.mockito.Mockito.withSettings().defaultAnswer(org.mockito.Mockito.CALLS_REAL_METHODS));

    @SuppressWarnings("unchecked")
    private final OperationsEnAttente operations = new OperationsEnAttente(repository, catalogue, new ObjectMapper(),
            mock(Validator.class), mock(MinioService.class), mock(NotificationService.class), mock(UserRepository.class),
            mock(ObjectProvider.class), mock(ControleCreation.class));

    private final UUID connue = UUID.randomUUID();

    ReferenceModifieeParEtapeTest() {
        when(catalogue.classeJpa("USER")).thenReturn(Optional.of(UtilisateurEntity.class));
        when(catalogue.createur("USER")).thenReturn(Optional.empty());
        when(catalogue.references(UNITE)).thenReturn(Optional.of(unites));
        when(unites.trouver(any(), any())).thenReturn(Optional.empty());
        when(unites.trouver(eq(connue.toString()), any()))
                .thenReturn(Optional.of(new OptionReference(connue.toString(), "DAF", "DAF — Direction")));
    }

    @Test
    @DisplayName("formulaire de modification d'un compte : unité organisationnelle proposée comme référence, sans « ID »")
    void proposeeCommeReference() {
        assertThat(operations.champsModification("USER", null))
                .filteredOn(c -> c.cle().equals("uniteOrganisationnelleId"))
                .extracting(ChampModifiableResponse::libelle, ChampModifiableResponse::type,
                        ChampModifiableResponse::reference)
                .containsExactly(tuple("Unité organisationnelle", TypeChamp.REFERENCE, UNITE));
    }

    @Test
    @DisplayName("unité inconnue saisie à une étape : REFERENCE_INTROUVABLE, rien n'est enregistré")
    void inconnueRefusee() {
        Throwable refus = catchThrowable(() -> operations.enregistrerModifications(tache(),
                new LinkedHashMap<>(Map.of("uniteOrganisationnelleId", UUID.randomUUID().toString())),
                UUID.randomUUID(), "Valideur"));

        assertThat(refus).isInstanceOf(ApiException.class);
        assertThat(((ApiException) refus).getCode()).isEqualTo("REFERENCE_INTROUVABLE");
        assertThat(refus.getMessage()).startsWith("Unité organisationnelle :");
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("unité existante : la saisie est enregistrée")
    void connueEnregistree() {
        operations.enregistrerModifications(tache(),
                new LinkedHashMap<>(Map.of("uniteOrganisationnelleId", connue.toString())), UUID.randomUUID(), "Valideur");

        ArgumentCaptor<WorkflowOperationEnAttenteEntity> op = ArgumentCaptor.forClass(WorkflowOperationEnAttenteEntity.class);
        verify(repository).save(op.capture());
        assertThat(op.getValue().getDonnees()).containsEntry("uniteOrganisationnelleId", connue.toString());
    }

    private static WorkflowTaskEntity tache() {
        WorkflowInstanceEntity instance = WorkflowInstanceEntity.builder().id(UUID.randomUUID())
                .entityName("USER").entityId(UUID.randomUUID().toString()).build();
        WorkflowEtapeDefinitionEntity etape = WorkflowEtapeDefinitionEntity.builder().id(UUID.randomUUID()).ordre(2).build();
        return WorkflowTaskEntity.builder().id(UUID.randomUUID()).workflowInstance(instance).etapeDefinition(etape).build();
    }
}
