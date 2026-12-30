package com.sodepa.erp.organigramme;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.audit.application.usecase.AuditEventPublisher;
import com.sodepa.erp.organigramme.application.inputs.CreerObjectifInput;
import com.sodepa.erp.organigramme.application.inputs.MettreAJourRealiseObjectifInput;
import com.sodepa.erp.organigramme.infrastructure.adapter.OrganigrammeAdapter;
import com.sodepa.erp.organigramme.infrastructure.repo.*;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.application.WorkflowService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

/**
 * Objectifs d'unité (lot 3) : ils s'écrivaient avec CREATE_BUDGET_PLAN, une
 * permission de l'ancien budget. Ajout, mise à jour du réalisé et suppression
 * exigent désormais MANAGE_OBJECTIF_UNITE, contrôlée dans l'adaptateur.
 */
@ExtendWith(MockitoExtension.class)
class ObjectifsUnitePermissionTest {

    @Mock private UniteOrganisationnelleRepository uniteRepository;
    @Mock private PosteRepository posteRepository;
    @Mock private AffectationPosteRepository affectationRepository;
    @Mock private OrganigrammeVersionRepository versionRepository;
    @Mock private DelegationPouvoirRepository delegationRepository;
    @Mock private UserRepository userRepository;
    @Mock private TypeStructureRepository typeStructureRepository;
    @Mock private ObjectifUniteRepository objectifRepository;
    @Mock private EmployeRepository employeRepository;
    @Mock private WorkflowService workflowService;
    @Mock private UtilsService utilsService;
    @Mock private AuditEventPublisher auditEventPublisher;

    private OrganigrammeAdapter adapter;

    @BeforeEach
    void preparer() {
        adapter = new OrganigrammeAdapter(uniteRepository, posteRepository, affectationRepository, versionRepository,
                delegationRepository, userRepository, typeStructureRepository, objectifRepository, employeRepository,
                workflowService, utilsService, new ObjectMapper(), auditEventPublisher, null, null, null, null, null, null);
        doThrow(new AccesRefuseException("refus")).when(utilsService).hasPermission(Permissions.MANAGE_OBJECTIF_UNITE);
    }

    @Test
    @DisplayName("sans MANAGE_OBJECTIF_UNITE, ajouter un objectif est refusé")
    void ajoutRefuse() {
        CreerObjectifInput input = CreerObjectifInput.builder().uniteId(UUID.randomUUID())
                .intitule("Naissances au ranch de Ndokayo").valeurCible(new BigDecimal("400")).build();
        assertThrows(AccesRefuseException.class, () -> adapter.ajouterObjectif(input));
        verifyNoInteractions(uniteRepository, objectifRepository);
    }

    @Test
    @DisplayName("sans MANAGE_OBJECTIF_UNITE, mettre à jour le réalisé est refusé")
    void miseAJourRefusee() {
        assertThrows(AccesRefuseException.class, () -> adapter.mettreAJourRealiseObjectif(
                new MettreAJourRealiseObjectifInput(UUID.randomUUID(), new BigDecimal("120"))));
        verifyNoInteractions(objectifRepository);
    }

    @Test
    @DisplayName("sans MANAGE_OBJECTIF_UNITE, supprimer un objectif est refusé")
    void suppressionRefusee() {
        assertThrows(AccesRefuseException.class, () -> adapter.supprimerObjectif(UUID.randomUUID()));
        verifyNoInteractions(objectifRepository);
    }
}
