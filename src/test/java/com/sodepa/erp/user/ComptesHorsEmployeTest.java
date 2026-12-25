package com.sodepa.erp.user;

import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.doublons.CreationContesteeException;
import com.sodepa.erp.user.infrastructure.adapter.regles.RegleCreationUser;
import com.sodepa.erp.workflow.application.creation.ControleCreation;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowOperationEnAttenteRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.authentication.application.ports.KeycloakProvisioningPort;
import com.sodepa.erp.authentication.application.ports.MotDePasseInitial;
import com.sodepa.erp.authentication.infrastructure.adapter.MotsDePasseProvisoires;
import com.sodepa.erp.comptabilite.generale.application.inputs.ValidateOrRejectSubmissionInput;
import com.sodepa.erp.share.*;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.user.application.inputs.CreateUserInput;
import com.sodepa.erp.user.application.inputs.UpdateUserInput;
import com.sodepa.erp.user.infrastructure.adapter.UserAdapter;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.event.UserEventInput;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.utils.UserManagementEnginePort;
import com.sodepa.erp.workflow.application.WorkflowService;
import com.sodepa.erp.workflow.application.WorkflowStateService;
import com.sodepa.erp.user.application.outputs.UserRecordSmartOutput;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * US-HAB-001 : l'écran Utilisateurs ne crée que des comptes hors employé, avec
 * une fin d'accès future, et la validation d'une création ne fait rien
 * d'autre que créer le compte. Le compte d'un employé n'a pas de fin d'accès.
 */
class ComptesHorsEmployeTest {

    private static final ZoneId DOUALA = ZoneId.of("Africa/Douala");
    private static final LocalDate AUJOURD_HUI = LocalDate.of(2026, 12, 7);

    private final UserRepository userRepo = mock(UserRepository.class);
    private final WorkflowService workflow = mock(WorkflowService.class);
    private final UtilsService utils = mock(UtilsService.class);
    private final KeycloakProvisioningPort keycloak = mock(KeycloakProvisioningPort.class);
    private final UserManagementEnginePort moteur = mock(UserManagementEnginePort.class);
    private final MotsDePasseProvisoires motsDePasse = mock(MotsDePasseProvisoires.class);
    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();
    private final UUID makerId = UUID.randomUUID();
    private final UUID checkerId = UUID.randomUUID();

    private UserAdapter adaptateur;

    @BeforeEach
    void preparer() {
        Clock horloge = Clock.fixed(AUJOURD_HUI.atStartOfDay(DOUALA).toInstant(), DOUALA);
        adaptateur = new UserAdapter(userRepo, workflow, mock(WorkflowStateService.class), mock(FileStorageService.class),
                json, utils, keycloak, moteur, horloge, motsDePasse,
                new ControleCreation(mock(MakerCheckerRequestJpaRepo.class), mock(WorkflowOperationEnAttenteRepository.class)),
                new RegleCreationUser(() -> adaptateur, userRepo));
        connecte(makerId);
        when(userRepo.findByUsername(anyString())).thenReturn(Optional.empty());
        when(userRepo.findByEmail(anyString())).thenReturn(Optional.empty());
    }

    private void connecte(UUID id) {
        when(utils.getCurrentUser()).thenReturn(new CurrentUserAuthenticationToken(id.toString(), "jwt",
                UserData.builder().userId(id.toString()).username("acteur").permissions(Set.of()).build()));
    }

    private CreateUserInput demande(LocalDate finAcces) {
        return new CreateUserInput("Ewane", "Marie", "m.ewane@cabinet-x.cm", Set.of("+237690000000"), finAcces, null);
    }

    @Test
    @DisplayName("création sans fin d'accès, ou avec une fin d'accès passée ou du jour : 400, rien n'est soumis")
    void finAccesObligatoireEtFuture() {
        for (LocalDate fin : new LocalDate[]{null, AUJOURD_HUI, AUJOURD_HUI.minusDays(1)}) {
            CreationContesteeException refus = assertThrows(CreationContesteeException.class,
                    () -> adaptateur.initCreateUser(demande(fin)), String.valueOf(fin));
            assertEquals("finAcces", refus.getVerification().constats().get(0).champ());
        }
        verifyNoInteractions(workflow);
    }

    @Test
    @DisplayName("la création validée donne un compte hors employé, avec sa fin d'accès, et rien d'autre")
    void creationValidee() {
        UUID compteId = UUID.randomUUID();
        LocalDate fin = AUJOURD_HUI.plusMonths(4);
        UserEventInput evenement = new UserEventInput(compteId, "m.ewane", "Ewane", "Marie", "m.ewane@cabinet-x.cm", null,
                Set.of("+237690000000"), fin, true, makerId.toString());
        UUID demandeId = UUID.randomUUID();
        when(workflow.findById(demandeId, MakerCheckerEntityName.USER)).thenReturn(MakerCheckerOutput.builder()
                .id(demandeId).entityName(MakerCheckerEntityName.USER).entityPk(compteId.toString())
                .maker(new UserRecordSmartOutput(makerId, "Maker", "", true))
                .status(MakerCheckerStatus.PENDING).payload(json.convertValue(evenement, Map.class))
                .createdAt(Instant.now()).checkerOperationType(MakerCheckerOperationType.CREATE).build());
        when(userRepo.findById(compteId)).thenReturn(Optional.empty());
        MotDePasseInitial provisoire = MotDePasseInitial.provisoire("Propre#Au#Compte7");
        when(motsDePasse.nouveau()).thenReturn(provisoire);
        when(keycloak.createKeycloakUser(any(), any(), any(), any(), any(), anyBoolean(), any())).thenReturn(UUID.randomUUID());
        connecte(checkerId);

        adaptateur.validateOrReject(new ValidateOrRejectSubmissionInput(demandeId, MakerCheckerStatus.ACCEPTED, "ok",
                MakerCheckerOperationType.CREATE));

        ArgumentCaptor<UtilisateurEntity> cree = ArgumentCaptor.forClass(UtilisateurEntity.class);
        verify(userRepo).save(cree.capture());
        assertEquals(NatureCompte.HORS_EMPLOYE, cree.getValue().getNatureCompte());
        assertEquals(fin, cree.getValue().getFinAcces());
        // Plus de démarrage déclenché par une création : seul le compte est écrit.
        verify(userRepo, never()).findByUsername("admin_maker");
        // #219 : mot de passe provisoire propre au compte, envoyé à son titulaire.
        verify(keycloak).createKeycloakUser(eq(compteId), any(), any(), any(), any(), anyBoolean(), eq(provisoire));
        verify(motsDePasse).envoyer(eq(evenement.email()), any(), eq(evenement.username()), eq("Propre#Au#Compte7"));
    }

    @Test
    @DisplayName("modifier le compte d'un employé avec une fin d'accès : 400")
    void pasDeFinAccesPourUnEmploye() {
        UtilisateurEntity paul = UtilisateurEntity.builder().id(UUID.randomUUID()).username("paul.mbarga")
                .natureCompte(NatureCompte.EMPLOYE).actif(true).build();
        when(userRepo.findById(paul.getId())).thenReturn(Optional.of(paul));

        RequeteInvalideException refus = assertThrows(RequeteInvalideException.class, () -> adaptateur.initUpdateUser(
                new UpdateUserInput(paul.getId(), "Mbarga", "Paul", "paul@sodepa.cm", Set.of("+237"), true, AUJOURD_HUI.plusDays(5))));
        assertEquals("FIN_ACCES_EMPLOYE", refus.getCode());
        verifyNoInteractions(workflow);
    }

    @Test
    @DisplayName("un compte hors employé garde une fin d'accès ; la réactiver exige de la prolonger ; les racines en sont exemptées")
    void finAccesDUnCompteHorsEmploye() {
        UtilisateurEntity ewane = UtilisateurEntity.builder().id(UUID.randomUUID()).username("m.ewane")
                .natureCompte(NatureCompte.HORS_EMPLOYE).finAcces(AUJOURD_HUI.minusDays(2)).actif(false).build();
        when(userRepo.findById(ewane.getId())).thenReturn(Optional.of(ewane));

        assertEquals("FIN_ACCES_OBLIGATOIRE", assertThrows(RequeteInvalideException.class, () -> adaptateur.initUpdateUser(
                new UpdateUserInput(ewane.getId(), "Ewane", "Marie", "m@x.cm", Set.of("+237"), false, null))).getCode());
        assertEquals("FIN_ACCES_PASSEE", assertThrows(RequeteInvalideException.class, () -> adaptateur.initUpdateUser(
                new UpdateUserInput(ewane.getId(), "Ewane", "Marie", "m@x.cm", Set.of("+237"), true, AUJOURD_HUI.minusDays(2)))).getCode());
        verifyNoInteractions(workflow);

        adaptateur.initUpdateUser(new UpdateUserInput(ewane.getId(), "Ewane", "Marie", "m@x.cm", Set.of("+237"), true, AUJOURD_HUI.plusMonths(1)));
        UtilisateurEntity racine = UtilisateurEntity.builder().id(UUID.randomUUID()).username("admin_checker")
                .natureCompte(NatureCompte.HORS_EMPLOYE).actif(true).build();
        when(userRepo.findById(racine.getId())).thenReturn(Optional.of(racine));
        adaptateur.initUpdateUser(new UpdateUserInput(racine.getId(), "Checker", "Admin", "a@x.cm", Set.of("+237"), true, null));

        verify(workflow, times(2)).submitChange(eq(MakerCheckerEntityName.USER), anyString(), anyMap(), eq(MakerCheckerOperationType.UPDATE));
    }
}
