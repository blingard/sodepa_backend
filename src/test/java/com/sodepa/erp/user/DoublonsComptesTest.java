package com.sodepa.erp.user;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.authentication.application.ports.KeycloakProvisioningPort;
import com.sodepa.erp.authentication.application.ports.MotDePasseInitial;
import com.sodepa.erp.authentication.infrastructure.adapter.MotsDePasseProvisoires;
import com.sodepa.erp.comptabilite.generale.application.inputs.ValidateOrRejectSubmissionInput;
import com.sodepa.erp.share.*;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constat;
import com.sodepa.erp.share.doublons.CreationContesteeException;
import com.sodepa.erp.share.doublons.VerificationCreation;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.user.application.IdentifiantsDeConnexion;
import com.sodepa.erp.user.application.inputs.CreateUserInput;
import com.sodepa.erp.user.application.outputs.UserRecordSmartOutput;
import com.sodepa.erp.user.infrastructure.adapter.UserAdapter;
import com.sodepa.erp.user.infrastructure.adapter.regles.RegleCreationUser;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.event.UserEventInput;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.utils.UserManagementEnginePort;
import com.sodepa.erp.workflow.application.WorkflowService;
import com.sodepa.erp.workflow.application.WorkflowStateService;
import com.sodepa.erp.workflow.application.creation.ControleCreation;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowOperationEnAttenteRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Doublons et identifiant des comptes (lot 3) : un compte de même e-mail est
 * un doublon certain, qui ne se force pas ; l'identifiant {@code prénom.nom}
 * est attribué à la création réelle, suffixé s'il est pris ; la photo déposée
 * est retirée de MinIO quand la demande échoue, est rejetée ou expire.
 */
class DoublonsComptesTest {

    private static final ZoneId DOUALA = ZoneId.of("Africa/Douala");
    private static final LocalDate AUJOURD_HUI = LocalDate.of(2026, 12, 7);
    private static final String PHOTO = "https://minio.sodepa.cm/erp/user/profile_pictures/marie.png";

    private final UserRepository comptes = mock(UserRepository.class);
    private final WorkflowService workflow = mock(WorkflowService.class);
    private final FileStorageService stockage = mock(FileStorageService.class);
    private final UtilsService utils = mock(UtilsService.class);
    private final KeycloakProvisioningPort keycloak = mock(KeycloakProvisioningPort.class);
    private final MotsDePasseProvisoires motsDePasse = mock(MotsDePasseProvisoires.class);
    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();
    private final UUID makerId = UUID.randomUUID();
    private final UUID checkerId = UUID.randomUUID();

    private UserAdapter adaptateur;

    @BeforeEach
    void preparer() {
        Clock horloge = Clock.fixed(AUJOURD_HUI.atStartOfDay(DOUALA).toInstant(), DOUALA);
        adaptateur = new UserAdapter(comptes, workflow, mock(WorkflowStateService.class), stockage, json, utils, keycloak,
                mock(UserManagementEnginePort.class), horloge, motsDePasse,
                new ControleCreation(mock(MakerCheckerRequestJpaRepo.class), mock(WorkflowOperationEnAttenteRepository.class)),
                new RegleCreationUser(() -> adaptateur, comptes));
        connecte(makerId);
        when(stockage.storeFileImage(any(), anyString())).thenReturn(PHOTO);
        when(motsDePasse.nouveau()).thenReturn(MotDePasseInitial.provisoire("Propre#Au#Compte7"));
        when(keycloak.createKeycloakUser(any(), any(), any(), any(), any(), anyBoolean(), any())).thenReturn(UUID.randomUUID());
    }

    @AfterEach
    void nettoyer() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    // ─── Doublon certain ────────────────────────────────────────────────────

    @Test
    @DisplayName("USER : un compte de même e-mail est un doublon certain (409), sans motif possible ; ni demande ni photo")
    void emailDejaPris() {
        when(comptes.memeEmail(CleMetier.de("m.ewane@cabinet-x.cm")))
                .thenReturn(List.<Object[]>of(new Object[]{UUID.randomUUID().toString(), "marie.ewane — Marie Ewane"}));

        CreationContesteeException refus = assertThrows(CreationContesteeException.class,
                () -> adaptateur.initCreateUser(demande(" M.Ewane@Cabinet-X.cm ", AUJOURD_HUI.plusMonths(3), photo())));
        assertEquals(HttpStatus.CONFLICT, refus.getStatus());
        assertEquals(Constat.DOUBLON_CERTAIN, refus.getCode());
        Constat constat = refus.getVerification().constats().getFirst();
        assertEquals("email", constat.champ());
        assertTrue(constat.bloquant(), "un doublon certain ne se maintient pas avec un motif");
        verifyNoInteractions(workflow, stockage);

        VerificationCreation verification = adaptateur.verifierCreation(
                demande("m.ewane@cabinet-x.cm", AUJOURD_HUI.minusDays(1), null));
        assertEquals(List.of("finAcces", "email"), verification.constats().stream().map(Constat::champ).toList());
        verifyNoInteractions(workflow, stockage);
        verify(comptes, never()).save(any());
    }

    @Test
    @DisplayName("USER : l'e-mail pris pendant l'attente bloque encore la création réelle")
    void emailPrisPendantLAttente() {
        UUID compteId = UUID.randomUUID();
        enAttente(compteId, null, MakerCheckerOperationType.CREATE);
        when(comptes.memeEmail(CleMetier.de("m.ewane@cabinet-x.cm")))
                .thenReturn(List.<Object[]>of(new Object[]{UUID.randomUUID().toString(), "m.ewane — Marie Ewane"}));
        connecte(checkerId);

        assertEquals(Constat.DOUBLON_CERTAIN, assertThrows(CreationContesteeException.class,
                () -> adaptateur.validateOrReject(decision(MakerCheckerStatus.ACCEPTED))).getCode());
        verify(comptes, never()).save(any());
        verifyNoInteractions(keycloak);
    }

    // ─── Identifiant de connexion ───────────────────────────────────────────

    @Test
    @DisplayName("USER : la demande part sans identifiant ; à la création, prénom.nom suffixé de 2 s'il est déjà pris")
    void identifiantAttribueALaCreation() {
        adaptateur.initCreateUser(demande("m.ewane@cabinet-x.cm", AUJOURD_HUI.plusMonths(3), null));
        verify(workflow).submitChange(eq(MakerCheckerEntityName.USER), anyString(),
                argThat(charge -> charge.get("username") == null), eq(MakerCheckerOperationType.CREATE), isNull(), any());

        UUID compteId = UUID.randomUUID();
        enAttente(compteId, null, MakerCheckerOperationType.CREATE);
        when(comptes.existsByUsernameIgnoreCase("marie.ewane")).thenReturn(true);
        connecte(checkerId);

        adaptateur.validateOrReject(decision(MakerCheckerStatus.ACCEPTED));

        ArgumentCaptor<UtilisateurEntity> cree = ArgumentCaptor.forClass(UtilisateurEntity.class);
        verify(comptes).save(cree.capture());
        assertEquals("marie.ewane2", cree.getValue().getUsername());
        verify(keycloak).createKeycloakUser(eq(compteId), eq("marie.ewane2"), any(), any(), any(), anyBoolean(), any());
    }

    @Test
    @DisplayName("identifiant : prénom.nom en minuscules, sans accents ni espaces, suffixé 2, 3… tant qu'il est pris")
    void identifiants() {
        assertEquals("marie.ewane", IdentifiantsDeConnexion.attribuer("Marie", "EWANE", s -> false));
        assertEquals("jean-eric.ndongo-essomba", IdentifiantsDeConnexion.attribuer(" Jean Éric ", "Ndongo  Essomba", s -> false));
        assertEquals("helene.ndiaye", IdentifiantsDeConnexion.attribuer("Hélène", "N'Diaye", s -> false));
        Set<String> pris = Set.of("marie.ewane", "marie.ewane2");
        assertEquals("marie.ewane3", IdentifiantsDeConnexion.attribuer("Marie", "Ewane", pris::contains));
        assertEquals("ewane", IdentifiantsDeConnexion.attribuer(null, "Ewane", s -> false));
        assertEquals("compte", IdentifiantsDeConnexion.attribuer(" ", null, s -> false));
        String long_ = IdentifiantsDeConnexion.attribuer("a".repeat(40), "b".repeat(40), s -> !s.endsWith("2"));
        assertTrue(long_.length() <= 64 && long_.endsWith("2"), long_);
    }

    // ─── Photo ──────────────────────────────────────────────────────────────

    @Test
    @DisplayName("photo : déposée puis retirée de MinIO si la transaction est annulée ; gardée si elle est validée")
    void photoRetireeALAnnulation() {
        TransactionSynchronizationManager.initSynchronization();
        when(workflow.submitChange(any(), anyString(), anyMap(), any(), any(), any())).thenThrow(new IllegalStateException("panne"));

        assertThrows(IllegalStateException.class,
                () -> adaptateur.initCreateUser(demande("m.ewane@cabinet-x.cm", AUJOURD_HUI.plusMonths(3), photo())));
        List<TransactionSynchronization> rappels = TransactionSynchronizationManager.getSynchronizations();
        assertEquals(1, rappels.size());

        rappels.forEach(r -> r.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));
        verify(stockage, never()).deleteFile(any());
        rappels.forEach(r -> r.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        verify(stockage).deleteFile("user/profile_pictures/marie.png");
    }

    @Test
    @DisplayName("photo : une demande de création rejetée retire la photo proposée")
    void photoRetireeAuRejet() {
        enAttente(UUID.randomUUID(), PHOTO, MakerCheckerOperationType.CREATE);
        connecte(checkerId);

        adaptateur.validateOrReject(decision(MakerCheckerStatus.REJECTED));

        verify(stockage).deleteFile("user/profile_pictures/marie.png");
        verify(comptes, never()).save(any());
    }

    @Test
    @DisplayName("photo : une demande expirée retire la photo proposée")
    void photoRetireeALExpiration() {
        enAttente(UUID.randomUUID(), PHOTO, MakerCheckerOperationType.CREATE);
        doThrow(new ConflitMetierException("DEMANDE_EXPIREE", "La demande a expiré."))
                .when(workflow).validate(any(), any(), any());
        connecte(checkerId);

        assertThrows(ConflitMetierException.class, () -> adaptateur.validateOrReject(decision(MakerCheckerStatus.ACCEPTED)));

        verify(stockage).deleteFile("user/profile_pictures/marie.png");
        verify(comptes, never()).save(any());
    }

    @Test
    @DisplayName("photo : remplacée par une modification validée, l'ancienne est retirée ; la nouvelle reste")
    void anciennePhotoRetireeApresRemplacement() {
        UUID compteId = UUID.randomUUID();
        String ancienne = "https://minio.sodepa.cm/erp/user/profile_pictures/ancienne.png";
        when(comptes.findById(compteId)).thenReturn(Optional.of(UtilisateurEntity.builder().id(compteId)
                .username("marie.ewane").nom("Ewane").prenom("Marie").email("m.ewane@cabinet-x.cm")
                .photoProfile(ancienne).actif(true).build()));
        enAttente(compteId, PHOTO, MakerCheckerOperationType.UPDATE);
        connecte(checkerId);

        adaptateur.validateOrReject(decision(MakerCheckerStatus.ACCEPTED));

        verify(stockage).deleteFile("user/profile_pictures/ancienne.png");
        verify(stockage, never()).deleteFile("user/profile_pictures/marie.png");
    }

    // ─── Outils ─────────────────────────────────────────────────────────────

    private final UUID demandeId = UUID.randomUUID();

    private void connecte(UUID id) {
        when(utils.getCurrentUser()).thenReturn(new CurrentUserAuthenticationToken(id.toString(), "jwt",
                UserData.builder().userId(id.toString()).username("acteur").permissions(Set.of()).build()));
    }

    private static MockMultipartFile photo() {
        return new MockMultipartFile("photoProfile", "marie.png", "image/png", new byte[]{1, 2, 3});
    }

    private static CreateUserInput demande(String email, LocalDate finAcces, MockMultipartFile photo) {
        return new CreateUserInput("Ewane", "Marie", email, Set.of("+237690000000"), finAcces, photo);
    }

    private void enAttente(UUID compteId, String photo, MakerCheckerOperationType operation) {
        UserEventInput evenement = new UserEventInput(compteId, null, "Ewane", "Marie", "m.ewane@cabinet-x.cm", photo,
                Set.of("+237690000000"), AUJOURD_HUI.plusMonths(3), true, makerId.toString());
        @SuppressWarnings("unchecked")
        Map<String, Object> charge = json.convertValue(evenement, Map.class);
        when(workflow.findById(demandeId, MakerCheckerEntityName.USER)).thenReturn(MakerCheckerOutput.builder()
                .id(demandeId).entityName(MakerCheckerEntityName.USER).entityPk(compteId.toString())
                .maker(new UserRecordSmartOutput(makerId, "Maker", "", true))
                .status(MakerCheckerStatus.PENDING).payload(charge)
                .createdAt(Instant.now()).expiredAt(Instant.now().plus(1, ChronoUnit.DAYS))
                .checkerOperationType(operation).build());
    }

    private ValidateOrRejectSubmissionInput decision(MakerCheckerStatus decision) {
        return new ValidateOrRejectSubmissionInput(demandeId, decision, "Motif de la décision", MakerCheckerOperationType.CREATE);
    }
}
