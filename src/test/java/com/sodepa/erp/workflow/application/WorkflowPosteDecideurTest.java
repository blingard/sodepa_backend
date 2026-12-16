package com.sodepa.erp.workflow.application;

import com.sodepa.erp.organigramme.infrastructure.adapter.PostesOccupes;
import com.sodepa.erp.organigramme.infrastructure.entities.DelegationPouvoirEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.DelegationPouvoirRepository;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.share.PosteData;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.infrastructure.entities.*;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowTacheRepository;
import com.sodepa.erp.workflow.presentation.requests.TraitTaskWorkflowRequest;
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
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Décide celui qui occupe le poste aujourd'hui, et il ne change que ce que l'étape ouvre. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WorkflowPosteDecideurTest {

    @Mock private WorkflowTacheRepository taches;
    @Mock private DelegationPouvoirRepository delegations;
    @Mock private WorkflowStateService etats;
    @Mock private PostesOccupes postesOccupes;
    @Mock private UtilsService utilsService;
    @Mock private com.sodepa.erp.rh.infrastructure.repo.EmployeRepository employes;

    @InjectMocks private WorkflowService service;

    private final PosteEntity daf = PosteEntity.builder().id(UUID.randomUUID()).codePoste("POSTE_DIRECTEUR_DAF").build();
    private final UtilisateurEntity designe = compte();
    private final UtilisateurEntity initiateur = compte();
    private WorkflowTaskEntity tache;

    @BeforeEach
    void preparer() {
        tache = WorkflowTaskEntity.builder().id(UUID.randomUUID())
                .workflowInstance(WorkflowInstanceEntity.builder().id(UUID.randomUUID()).initiateur(initiateur).build())
                .assignePoste(daf).assigneUser(designe)
                .etapeActeur(WorkflowEtapeActeurDefinitionEntity.builder().build())
                .etapeDefinition(WorkflowEtapeDefinitionEntity.builder().codeEtape("E1")
                        .typeEtape(TypeEtapeWorkflow.VALIDATION_HUMAINE).actif(true).build())
                .modeActionValidation(ValidationStepActionMode.OPTIONAL_FILE_OR_ATTRIBUTE)
                .intituleAction("Visa du DAF").build();
        when(taches.findById(tache.getId())).thenReturn(Optional.of(tache));
    }

    private static UtilisateurEntity compte() {
        return UtilisateurEntity.builder().id(UUID.randomUUID()).username("u").actif(true).build();
    }

    private static UserData connecte(UUID id, PosteEntity poste) {
        Set<PosteData> postes = Set.of();
        if (poste != null) {
            PosteData p = mock(PosteData.class);
            when(p.id()).thenReturn(poste.getId().toString());
            postes = Set.of(p);
        }
        return new UserData("c", "C", id.toString(), Set.of(), "c@sodepa.cm",
                Set.of(Permissions.WORKFLOW_DECISION), "s", "j", UUID.randomUUID().toString(), postes);
    }

    private TraitTaskWorkflowRequest requete() {
        return TraitTaskWorkflowRequest.builder().workflowTaskId(tache.getId())
                .decision(WorkflowDecision.APPROUVED).build();
    }

    private void decider(UUID id, PosteEntity poste) {
        ReflectionTestUtils.invokeMethod(service, "processHumanValidation", tache, requete(), connecte(id, poste), null);
    }

    private void champs(Map<String, Object> champs) {
        ReflectionTestUtils.invokeMethod(service, "exigerChampsAutorises", tache, champs);
    }

    @Test
    @DisplayName("le nouvel occupant du poste décide, même si la tâche a été créée pour son prédécesseur")
    void nouvelOccupant() {
        assertDoesNotThrow(() -> decider(UUID.randomUUID(), daf));
    }

    @Test
    @DisplayName("la personne désignée qui a quitté le poste ne décide plus")
    void ancienOccupant() {
        assertThrows(AccesRefuseException.class, () -> decider(designe.getId(), null));
    }

    @Test
    @DisplayName("sans poste, la personne désignée décide")
    void sansPoste() {
        tache.setAssignePoste(null);
        assertDoesNotThrow(() -> decider(designe.getId(), null));
        assertThrows(AccesRefuseException.class, () -> decider(UUID.randomUUID(), daf));
    }

    @Test
    @DisplayName("la révision revient à l'auteur, pas aux autres occupants de son poste")
    void revision() {
        tache.setIntituleAction("Révision / Correction");
        tache.setAssigneUser(initiateur);
        assertDoesNotThrow(() -> decider(initiateur.getId(), null));
        assertThrows(AccesRefuseException.class, () -> decider(UUID.randomUUID(), daf));
    }

    @Test
    @DisplayName("seule vaut la délégation donnée par un occupant du poste")
    void delegation() {
        UUID moi = UUID.randomUUID();
        DelegationPouvoirEntity delegation = new DelegationPouvoirEntity();
        delegation.setDelegant(designe);
        delegation.setDateDebut(Instant.now().minusSeconds(60));
        delegation.setDateFin(Instant.now().plusSeconds(60));
        when(delegations.findByDelegataireIdAndStatut(eq(moi), any())).thenReturn(List.of(delegation));

        assertThrows(AccesRefuseException.class, () -> decider(moi, null));

        EmployeEntity occupant = new EmployeEntity();
        occupant.setUtilisateur(designe);
        when(postesOccupes.titulaires(daf.getId())).thenReturn(List.of(occupant));
        assertDoesNotThrow(() -> decider(moi, null));
    }

    @Test
    @DisplayName("un contrôle automatique ne se valide pas par le premier venu")
    void controleAuto() {
        tache.getEtapeDefinition().setTypeEtape(TypeEtapeWorkflow.CONTROLE_AUTO);
        UserData passant = connecte(UUID.randomUUID(), null);
        when(utilsService.getCurrentUserData()).thenReturn(passant);
        assertThrows(AccesRefuseException.class, () -> service.traiterTache(requete()));
    }

    @Test
    @DisplayName("le valideur change les champs métier du dossier, jamais un identifiant, un statut ou un champ ajouté")
    void champsDuValideur() {
        when(etats.getLatestMergedDataMap(any())).thenReturn(Map.of("montant", 1, "libelle", "x",
                "banqueId", "b", "statut", "BROUILLON", "createdAt", "t", "makerCheckerRequestId", "r"));
        assertDoesNotThrow(() -> champs(null));
        assertDoesNotThrow(() -> champs(Map.of("montant", 2, "libelle", "y")));
        for (String interdit : List.of("banqueId", "statut", "createdAt", "makerCheckerRequestId", "inconnu")) {
            assertThrows(RequeteInvalideException.class, () -> champs(Map.of(interdit, "z")), interdit);
        }
    }

    @Test
    @DisplayName("une étape qui fixe ses champs n'ouvre que ceux-là")
    void champsDeLEtape() {
        when(etats.getLatestMergedDataMap(any())).thenReturn(Map.of("montant", 1, "imputation", "6011"));
        tache.getEtapeActeur().setDonnees(Map.of("imputation", "string"));
        assertDoesNotThrow(() -> champs(Map.of("imputation", "6012")));
        assertThrows(RequeteInvalideException.class, () -> champs(Map.of("montant", 2)));
    }

    @Test
    @DisplayName("l'auteur qui corrige change ce qu'il a saisi, rien d'autre")
    void champsDeLAuteur() {
        tache.setIntituleAction("Révision / Correction");
        tache.getEtapeActeur().setDonnees(Map.of("autre", "string"));
        when(etats.getLatestMergedDataMap(any())).thenReturn(Map.of("montant", 1, "makerCheckerRequestId", "x"));
        assertDoesNotThrow(() -> champs(Map.of("montant", 2)));
        assertThrows(RequeteInvalideException.class, () -> champs(Map.of("statut", "ACCEPTED")));
        assertThrows(RequeteInvalideException.class, () -> champs(Map.of("makerCheckerRequestId", "y")));
    }

    @Test
    @DisplayName("hors du moteur, une demande ne se tranche pas ; le mot de passe provisoire et le traitement sans auteur, si")
    void decisionHorsMoteur() {
        com.sodepa.erp.share.MakerCheckerRequestEntity demande = new com.sodepa.erp.share.MakerCheckerRequestEntity();
        demande.setEntityName(com.sodepa.erp.utils.MakerCheckerEntityName.BANQUE);
        demande.setMakerId(UUID.randomUUID().toString());
        demande.setWorkflowInstanceId(UUID.randomUUID());
        java.util.function.Consumer<com.sodepa.erp.utils.MakerCheckerStatus> trancher = st ->
                ReflectionTestUtils.invokeMethod(service, "exigerDecisionDuMoteur", demande, st);

        assertEquals("DECISION_PAR_CIRCUIT", assertThrows(com.sodepa.erp.share.erreurs.ConflitMetierException.class,
                () -> trancher.accept(com.sodepa.erp.utils.MakerCheckerStatus.ACCEPTED)).getCode());
        assertThrows(com.sodepa.erp.share.erreurs.ConflitMetierException.class,
                () -> trancher.accept(com.sodepa.erp.utils.MakerCheckerStatus.REJECTED));
        assertDoesNotThrow(() -> trancher.accept(com.sodepa.erp.utils.MakerCheckerStatus.EXPIRED));
        assertDoesNotThrow(() -> DecisionDuMoteur.pendant(() -> trancher.accept(com.sodepa.erp.utils.MakerCheckerStatus.ACCEPTED)));
        assertFalse(DecisionDuMoteur.enCours());

        demande.setEntityName(com.sodepa.erp.utils.MakerCheckerEntityName.MOT_DE_PASSE_PROVISOIRE);
        assertDoesNotThrow(() -> trancher.accept(com.sodepa.erp.utils.MakerCheckerStatus.ACCEPTED));
        demande.setEntityName(com.sodepa.erp.utils.MakerCheckerEntityName.BANQUE);
        demande.setWorkflowInstanceId(null);
        demande.setMakerId("SYSTEM");
        assertDoesNotThrow(() -> trancher.accept(com.sodepa.erp.utils.MakerCheckerStatus.ACCEPTED));
    }

    @Test
    @DisplayName("un circuit archivé garde son code d'origine pour ses dossiers, et libère ce code")
    void archive() {
        WorkflowDefinitionEntity circuit = WorkflowDefinitionEntity.builder().id(UUID.randomUUID())
                .code("X".repeat(60)).version(2).build();
        circuit.archiver();
        assertTrue(circuit.estArchive());
        assertFalse(circuit.isActif());
        assertEquals(60, circuit.getCode().length());

        WorkflowDefinitionEntity court = WorkflowDefinitionEntity.builder().id(UUID.randomUUID())
                .code("WF-BANQUE").version(1).build();
        assertEquals("WF-BANQUE", court.getCodeCircuit());
        court.archiver();
        assertNotEquals("WF-BANQUE", court.getCode());
        assertEquals("WF-BANQUE", court.getCodeCircuit());
    }
}
