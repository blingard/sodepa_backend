package com.sodepa.erp.workflow.application;

import com.sodepa.erp.achats.application.AchatsService;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.BankAdapter;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.EcritureAdapter;
import com.sodepa.erp.formation.application.FormationService;
import com.sodepa.erp.share.CurrentUserAuthenticationToken;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.tresorerie.regies.application.RegiesTresorerieService;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.utils.UserManagementEnginePort;
import com.sodepa.erp.utils.UserOutput;
import com.sodepa.erp.workflow.application.operations.CatalogueOperations;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Lot 2 : l'orchestrateur n'avale plus les refus des adaptateurs, n'appose plus
 * les signatures d'une régie à la place du DAF et du DG, et un circuit sur un
 * plan de formation n'appose qu'un visa.
 */
class WorkflowCompletionOrchestratorTest {

    private final UUID valideur = UUID.randomUUID();
    private WorkflowCompletionOrchestrator orchestrateur;
    private final MakerCheckerRequestJpaRepo demandes = mock(MakerCheckerRequestJpaRepo.class);
    private BankAdapter banques;
    private EcritureAdapter ecritures;
    private RegiesTresorerieService regies;
    private FormationService formation;
    private AchatsService achats;
    private CatalogueOperations operations;

    @BeforeEach
    void preparer() {
        orchestrateur = new WorkflowCompletionOrchestrator();
        UserManagementEnginePort moteur = mock(UserManagementEnginePort.class);
        banques = mock(BankAdapter.class);
        ecritures = mock(EcritureAdapter.class);
        regies = mock(RegiesTresorerieService.class);
        formation = mock(FormationService.class);
        achats = mock(AchatsService.class);
        operations = mock(CatalogueOperations.class);
        ReflectionTestUtils.setField(orchestrateur, "achatsService", achats);
        ReflectionTestUtils.setField(orchestrateur, "catalogueOperations", operations);
        ReflectionTestUtils.setField(orchestrateur, "userManagementEnginePort", moteur);
        ReflectionTestUtils.setField(orchestrateur, "makerCheckerRepo", demandes);
        ReflectionTestUtils.setField(orchestrateur, "bankAdapter", banques);
        ReflectionTestUtils.setField(orchestrateur, "ecritureAdapter", ecritures);
        ReflectionTestUtils.setField(orchestrateur, "regiesTresorerieService", regies);
        ReflectionTestUtils.setField(orchestrateur, "formationService", formation);

        UserOutput daf = UserOutput.builder().id(valideur).username("desire.wetjeng").nom("WETJENG").prenom("Désiré")
                .email("daf@sodepa.cm").actif(true).telephones(Set.of())
                .permissions(Set.of(Permissions.VALIDATE_OR_REJECT_BANK_INFO)).build();
        when(moteur.resolveAuthContext(valideur)).thenReturn(new UserManagementEnginePort.AuthContext(daf, Set.of()));
    }

    @AfterEach
    void nettoyer() {
        SecurityContextHolder.clearContext();
    }

    private MakerCheckerRequestEntity demande(MakerCheckerEntityName objet) {
        MakerCheckerRequestEntity req = new MakerCheckerRequestEntity();
        req.setId(UUID.randomUUID());
        req.setEntityName(objet);
        req.setEntityPk(UUID.randomUUID().toString());
        req.setMakerId(UUID.randomUUID().toString());
        req.setStatus(MakerCheckerStatus.PENDING);
        return req;
    }

    @Test
    @DisplayName("un conflit métier levé par l'adaptateur remonte : la décision du circuit est annulée, pas ignorée")
    void conflitPropage() {
        ConflitMetierException conflit = new ConflitMetierException("DOUBLON", "Cette banque existe déjà.");
        doThrow(conflit).when(banques).validateOrReject(any());

        assertSame(conflit, assertThrows(ConflitMetierException.class, () -> orchestrateur.executeMakerCheckerDecision(
                demande(MakerCheckerEntityName.BANQUE), MakerCheckerStatus.ACCEPTED, "ok", valideur)));
        assertNull(SecurityContextHolder.getContext().getAuthentication(), "le contexte de sécurité est restauré");
    }

    @Test
    @DisplayName("remise de mot de passe d'un compte sensible : refusée hors de l'écran des comptes, jamais close sans mot de passe remis")
    void remiseMotDePasseHorsEcranRefusee() {
        MakerCheckerRequestEntity req = demande(MakerCheckerEntityName.MOT_DE_PASSE_PROVISOIRE);

        ConflitMetierException e = assertThrows(ConflitMetierException.class, () -> orchestrateur.executeMakerCheckerDecision(
                req, MakerCheckerStatus.ACCEPTED, "ok", valideur));
        assertEquals("DECISION_PAR_ECRAN_COMPTES", e.getCode());
        assertEquals(MakerCheckerStatus.PENDING, req.getStatus(), "la demande reste à trancher");
    }

    @Test
    @DisplayName("une requête invalide levée par l'adaptateur remonte aussi")
    void requeteInvalidePropagee() {
        doThrow(new RequeteInvalideException("RIB_INVALIDE", "RIB invalide.")).when(banques).validateOrReject(any());

        assertThrows(RequeteInvalideException.class, () -> orchestrateur.executeMakerCheckerDecision(
                demande(MakerCheckerEntityName.BANQUE), MakerCheckerStatus.ACCEPTED, "ok", valideur));
    }

    @Test
    @DisplayName("un circuit sans demande liée n'applique rien à l'écriture, même si une demande l'attend")
    void circuitEtrangerSansEffet() {
        MakerCheckerRequestEntity attente = demande(MakerCheckerEntityName.ECRITURE);
        when(demandes.findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(any(), any(), any()))
                .thenReturn(List.of(attente));

        orchestrateur.onWorkflowCompleted(new WorkflowInstanceCompletedEvent(
                UUID.randomUUID(), "WF-ECRITURE", "ECRITURE", attente.getEntityPk(), "VISA", valideur, null));

        verifyNoInteractions(ecritures);
    }

    @Test
    @DisplayName("le circuit d'une écriture tranche sa demande, et un refus remonte")
    void ecritureRefusPropage() {
        MakerCheckerRequestEntity liee = demande(MakerCheckerEntityName.ECRITURE);
        UUID circuit = UUID.randomUUID();
        when(demandes.findByWorkflowInstanceId(circuit)).thenReturn(Optional.of(liee));
        doThrow(new ConflitMetierException("VALIDATEUR_EST_AUTEUR", "Auteur.")).when(ecritures).validateOrReject(any());

        assertThrows(ConflitMetierException.class, () -> orchestrateur.onWorkflowCompleted(new WorkflowInstanceCompletedEvent(
                circuit, "WF-ECRITURE", "ECRITURE", liee.getEntityPk(), "VISA", valideur, null)));
    }

    @Test
    @DisplayName("l'approbation d'un approvisionnement de régie ne signe ni pour le DAF ni pour le DG")
    void regieSansSignatureAutomatique() {
        orchestrateur.executeMakerCheckerDecision(
                demande(MakerCheckerEntityName.REGIE_APPROVISIONNEMENT), MakerCheckerStatus.ACCEPTED, "ok", valideur);

        verify(regies).validateOrRejectApprovisionnement(any());
        verify(regies, never()).signerDaf(any());
        verify(regies, never()).signerDgEtDebloquer(any(), any());
    }

    @Test
    @DisplayName("un circuit approuvé sur un plan de formation appose le seul visa qui manque")
    void planFormationUnSeulVisa() {
        UUID plan = UUID.randomUUID();
        orchestrateur.onWorkflowCompleted(new WorkflowInstanceCompletedEvent(
                UUID.randomUUID(), "WF-FORMATION", "FORMATION_PLAN", plan.toString(), "VISA", valideur, null));

        verify(formation).apposerVisaSuivant(plan);
        verify(formation, never()).viserSdrh(any());
        verify(formation, never()).viserDaf(any());
        verify(formation, never()).approuverDg(any());
    }

    /** Droits de la session au moment où l'adaptateur tranche. */
    private static Set<Permissions> droitsDeLaSession() {
        return ((CurrentUserAuthenticationToken) SecurityContextHolder.getContext().getAuthentication())
                .getUserData().orElseThrow().permissions();
    }

    @Test
    @DisplayName("#281 : un valideur intermédiaire rejette sans le droit de décision de l'objet ; il ne peut toujours pas l'accepter")
    void rejetParUnValideurIntermediaire() {
        java.util.List<Set<Permissions>> vus = new java.util.ArrayList<>();
        doAnswer(i -> vus.add(droitsDeLaSession())).when(achats).validateOrRejectExpressionBesoin(any());

        orchestrateur.executeMakerCheckerDecision(
                demande(MakerCheckerEntityName.EXPRESSION_BESOIN), MakerCheckerStatus.REJECTED, "Non prioritaire", valideur);
        orchestrateur.executeMakerCheckerDecision(
                demande(MakerCheckerEntityName.EXPRESSION_BESOIN), MakerCheckerStatus.ACCEPTED, "ok", valideur);

        assertEquals(Set.of(Permissions.VALIDATE_OR_REJECT_BANK_INFO, Permissions.VALIDATE_EXPRESSION,
                Permissions.ACHATS_TOUTES_STRUCTURES), vus.get(0), "le rejet emprunte les droits de l'objet, rien d'autre");
        assertEquals(Set.of(Permissions.VALIDATE_OR_REJECT_BANK_INFO), vus.get(1), "l'acceptation garde les droits propres");
        assertNull(SecurityContextHolder.getContext().getAuthentication(), "aucun droit prêté ne survit au rejet");
    }

    @Test
    @DisplayName("#281 : la personne connectée qui rejette retrouve sa session et ses seuls droits")
    void rejetParLaPersonneConnectee() {
        com.sodepa.erp.share.UserData session = new com.sodepa.erp.share.UserData("c.gestion", "Contrôle de gestion",
                valideur.toString(), Set.of(), null, Set.of(Permissions.WORKFLOW_DECISION), "s", "jwt", "iam", Set.of());
        CurrentUserAuthenticationToken jeton = new CurrentUserAuthenticationToken("c.gestion", "N/A", List.of(), session);
        SecurityContextHolder.getContext().setAuthentication(jeton);
        doThrow(new ConflitMetierException("DEMANDE_EXPIREE", "Expirée.")).when(achats).validateOrRejectExpressionBesoin(any());

        assertThrows(ConflitMetierException.class, () -> orchestrateur.executeMakerCheckerDecision(
                demande(MakerCheckerEntityName.EXPRESSION_BESOIN), MakerCheckerStatus.REJECTED, "Non", valideur));

        assertSame(jeton, SecurityContextHolder.getContext().getAuthentication(), "la session est rendue même après un refus");
        assertEquals(Set.of(Permissions.WORKFLOW_DECISION), droitsDeLaSession());
    }

    @Test
    @DisplayName("l'auteur de la demande ne la rejette pas, même avec les droits prêtés par le moteur")
    void auteurNeRejettePas() {
        MakerCheckerRequestEntity req = demande(MakerCheckerEntityName.EXPRESSION_BESOIN);
        req.setMakerId(valideur.toString());

        assertThrows(com.sodepa.erp.share.erreurs.AccesRefuseException.class, () -> orchestrateur.executeMakerCheckerDecision(
                req, MakerCheckerStatus.REJECTED, "Non", valideur));
        verifyNoInteractions(achats);
    }

    @Test
    @DisplayName("une opération disparue du catalogue ne s'accepte plus, mais se rejette")
    void operationDisparueSeRejette() {
        MakerCheckerRequestEntity req = demande(MakerCheckerEntityName.OPERATION);
        when(operations.decisionPour(any())).thenReturn(Optional.empty());

        assertEquals("OPERATION_INCONNUE", assertThrows(ConflitMetierException.class, () -> orchestrateur
                .executeMakerCheckerDecision(req, MakerCheckerStatus.ACCEPTED, "ok", valideur)).getCode());
        orchestrateur.executeMakerCheckerDecision(req, MakerCheckerStatus.REJECTED, "Sans objet", valideur);

        assertEquals(MakerCheckerStatus.REJECTED, req.getStatus());
        verify(operations, never()).executer(any());
    }

    @Test
    @DisplayName("un visa de plan refusé (même personne) remonte au valideur")
    void planFormationVisaRefusePropage() {
        UUID plan = UUID.randomUUID();
        when(formation.apposerVisaSuivant(plan)).thenThrow(new ConflitMetierException("VISAS_MEME_PERSONNE", "Autre personne."));

        assertThrows(ConflitMetierException.class, () -> orchestrateur.onWorkflowCompleted(new WorkflowInstanceCompletedEvent(
                UUID.randomUUID(), "WF-FORMATION", "FORMATION_PLAN", plan.toString(), "VISA", valideur, null)));
    }
}
