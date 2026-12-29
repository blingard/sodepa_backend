package com.sodepa.erp.authorisation;

import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationProfilCompte;
import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationProfilFonctionnel;
import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationProfilPoste;
import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationRegleSod;
import com.sodepa.erp.workflow.application.creation.ControleCreation;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowOperationEnAttenteRepository;
import com.sodepa.erp.authentication.application.ports.MotDePasseInitial;
import com.sodepa.erp.authentication.infrastructure.adapter.AuthenticationAdapter;
import com.sodepa.erp.authorisation.application.IamGouvernanceService;
import com.sodepa.erp.authorisation.application.OperationProfil;
import com.sodepa.erp.authorisation.application.ProfilsSousControle;
import com.sodepa.erp.authorisation.infrastructure.entities.AffectationProfilUtilisateurEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilPosteEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.RegleSodEntity;
import com.sodepa.erp.authorisation.infrastructure.repo.AffectationProfilUtilisateurRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilFonctionnelRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilPosteRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.RegleSodRepository;
import com.sodepa.erp.authorisation.presentation.requests.DemandeProfilFonctionnelRequest;
import com.sodepa.erp.authorisation.presentation.requests.DemandeRegleSodRequest;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.organigramme.infrastructure.entities.AffectationPosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutAffectation;
import com.sodepa.erp.organigramme.infrastructure.repo.AffectationPosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.utils.UserManagementEnginePort;
import com.sodepa.erp.workflow.application.WorkflowService;
import jakarta.ws.rs.core.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.admin.client.resource.UsersResource;
import org.keycloak.representations.idm.UserRepresentation;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Tests de sécurité pour le ticket #217 :
 * <ul>
 *   <li>{@code CRIT-01} &amp; {@code LOW-02} : workflow / maker-checker sur les profils fonctionnels,
 *       anti-auto-élévation, SoD croisée sur porteurs directs et titulaires de postes, éviction cache globale ;</li>
 *   <li>{@code HIGH-01} : workflow / maker-checker sur la matrice SoD et protection des règles socles/bloquantes ;</li>
 *   <li>{@code HIGH-02} : mot de passe initial Keycloak marqué {@code temporary = true} ;</li>
 *   <li>{@code MED-03} : plafonds explicites {@code max-page-size} et {@code multipart} dans {@code application.yml}.</li>
 * </ul>
 */
class IamDurcissementSecuriteTest {

    private static final Instant MAINTENANT = Instant.parse("2026-12-07T11:00:00Z");
    private static final Clock HORLOGE = Clock.fixed(MAINTENANT, ZoneId.of("Africa/Douala"));

    @Test
    @DisplayName("CRIT-01 : créer/modifier un profil passe par le workflow maker-checker et interdit l'auto-validation")
    void profilFonctionnelPasseParWorkflowMakerChecker() {
        IamGouvernanceService iam = mock(IamGouvernanceService.class);
        MakerCheckerRequestJpaRepo demandes = mock(MakerCheckerRequestJpaRepo.class);
        WorkflowService workflowService = mock(WorkflowService.class);
        UtilsService utilsService = mock(UtilsService.class);
        UserRepository utilisateurs = mock(UserRepository.class);
        PosteRepository postes = mock(PosteRepository.class);
        ProfilFonctionnelRepository profils = mock(ProfilFonctionnelRepository.class);

        UUID auteurId = UUID.randomUUID();
        UUID valideurId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();

        ProfilsSousControle controle = new ProfilsSousControle(
                iam,
                new CircuitReferentielBudgetaire(demandes, workflowService, utilsService, utilisateurs, HORLOGE),
                demandes, utilisateurs, postes, profils, mock(RegleSodRepository.class), utilsService, HORLOGE,
                new ControleCreation(demandes, mock(WorkflowOperationEnAttenteRepository.class)),
                new RegleCreationProfilCompte(iam), new RegleCreationProfilPoste(iam, mock(ProfilPosteRepository.class)),
                new RegleCreationProfilFonctionnel(iam, profils), new RegleCreationRegleSod(iam, mock(RegleSodRepository.class))
        );

        when(iam.controlerProfilFonctionnel(any())).thenReturn(Optional.empty());
        when(demandes.findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(any(), eq(MakerCheckerEntityName.PROFIL_FONCTIONNEL), eq(MakerCheckerStatus.PENDING)))
                .thenReturn(List.of());
        when(workflowService.submitChange(eq(MakerCheckerEntityName.PROFIL_FONCTIONNEL), any(), any(), eq(MakerCheckerOperationType.CREATE), any(), any()))
                .thenReturn(requestId);

        // Création : le code n'est pas saisi, il est attribué à la validation (PF-AAAA-NNNN).
        DemandeProfilFonctionnelRequest req = new DemandeProfilFonctionnelRequest(
                null, "Contrôleur de gestion", "Desc",
                new BigDecimal("5000000"), true, Set.of(Permissions.GET_BUDGET_LIGNE_INFO), null
        );
        SubmissionOutput sortie = controle.demanderProfilFonctionnel(req);
        assertEquals(requestId, sortie.requestId());
        verify(utilsService).hasPermission(Permissions.INIT_UPDATE_USER);
        verify(iam, never()).creerOuMettreAJourProfil(any());

        // Construire la demande en attente telle que soumise
        ArgumentCaptor<Map<String, Object>> payloadCaptor = ArgumentCaptor.forClass(Map.class);
        verify(workflowService).submitChange(eq(MakerCheckerEntityName.PROFIL_FONCTIONNEL), any(), payloadCaptor.capture(), eq(MakerCheckerOperationType.CREATE), any(), any());

        MakerCheckerRequestEntity pending = new MakerCheckerRequestEntity();
        pending.setId(requestId);
        pending.setEntityName(MakerCheckerEntityName.PROFIL_FONCTIONNEL);
        pending.setEntityPk(sortie.entityId().toString());
        pending.setMakerId(auteurId.toString());
        pending.setStatus(MakerCheckerStatus.PENDING);
        pending.setCheckerOperationType(MakerCheckerOperationType.CREATE);
        pending.setPayload(payloadCaptor.getValue());
        pending.setExpiredAt(MAINTENANT.plus(1, ChronoUnit.DAYS));
        when(demandes.findById(requestId)).thenReturn(Optional.of(pending));

        // 1. Auto-validation par l'auteur -> refusée
        when(utilsService.getCurrentUserData()).thenReturn(userData(auteurId));
        assertThrows(ConflitMetierException.class,
                () -> controle.deciderProfilFonctionnel(requestId, MakerCheckerStatus.ACCEPTED, "ok"));
        verify(iam, never()).creerOuMettreAJourProfil(any());
        verify(iam, never()).creerProfilDepuisCircuit(any());

        // 2. Validation par un second utilisateur habilité -> appliquée
        when(utilsService.getCurrentUserData()).thenReturn(userData(valideurId));
        controle.deciderProfilFonctionnel(requestId, MakerCheckerStatus.ACCEPTED, "Approuvé par valideur");

        ArgumentCaptor<ProfilFonctionnelEntity> profilCaptor = ArgumentCaptor.forClass(ProfilFonctionnelEntity.class);
        verify(iam).creerProfilDepuisCircuit(profilCaptor.capture());
        assertNull(profilCaptor.getValue().getCode(), "le code est attribué par la création, pas par la demande");
        assertEquals(Set.of(Permissions.GET_BUDGET_LIGNE_INFO), profilCaptor.getValue().getPermissions());
        assertTrue(profilCaptor.getValue().isMfaRequis());
    }

    @Test
    @DisplayName("CRIT-01 & LOW-02 : auto-élévation bloquée (porteur direct ou poste), SoD croisée bloquée et cache global invalidé")
    void antiAutoElevationSodCroiseeEtEvictionCachePostes() {
        ProfilFonctionnelRepository profilRepo = mock(ProfilFonctionnelRepository.class);
        AffectationProfilUtilisateurRepository affProfilRepo = mock(AffectationProfilUtilisateurRepository.class);
        RegleSodRepository regleRepo = mock(RegleSodRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        ProfilPosteRepository profilPosteRepo = mock(ProfilPosteRepository.class);
        PosteRepository posteRepo = mock(PosteRepository.class);
        AffectationPosteRepository affPosteRepo = mock(AffectationPosteRepository.class);
        UtilsService utilsService = mock(UtilsService.class);
        UserManagementEnginePort enginePort = mock(UserManagementEnginePort.class);

        IamGouvernanceService iam = new IamGouvernanceService(
                profilRepo, affProfilRepo, regleRepo, userRepo, null, null,
                profilPosteRepo, posteRepo, affPosteRepo
        );
        ReflectionTestUtils.setField(iam, "utilsService", utilsService);
        ReflectionTestUtils.setField(iam, "userManagementEnginePort", enginePort);

        UUID profilId = UUID.randomUUID();
        UUID acteurId = UUID.randomUUID();
        UUID posteId = UUID.randomUUID();
        ProfilFonctionnelEntity existant = ProfilFonctionnelEntity.builder()
                .id(profilId).code("PROFIL_ADMIN_TECH").libelle("Admin Tech").actif(true)
                .permissions(new HashSet<>(Set.of(Permissions.INIT_UPDATE_USER)))
                .build();
        when(profilRepo.findByCodeIgnoreCase("PROFIL_ADMIN_TECH")).thenReturn(Optional.of(existant));
        when(regleRepo.findByActifTrueOrderByCodeRegleAsc()).thenReturn(List.of());

        // Cas A : l'appelant porte ce profil directement -> auto-élévation refusée
        when(utilsService.getCurrentUserIdOrNull()).thenReturn(acteurId);
        when(affProfilRepo.findByUtilisateurIdAndActifTrue(acteurId)).thenReturn(List.of(
                AffectationProfilUtilisateurEntity.builder().utilisateurId(acteurId).profil(existant).actif(true).build()
        ));
        when(affPosteRepo.findByEmployeUtilisateurIdAndStatut(acteurId, StatutAffectation.ACTIF)).thenReturn(List.of());

        ProfilFonctionnelEntity modif = ProfilFonctionnelEntity.builder()
                .code("PROFIL_ADMIN_TECH").libelle("Admin Tech")
                .permissions(Set.of(Permissions.INIT_UPDATE_USER, Permissions.VALIDATE_OR_REJECT_USER))
                .mfaRequis(true).build();
        assertThrows(ConflitMetierException.class, () -> iam.controlerProfilFonctionnel(modif));

        // Cas B : un tiers valide -> MFA propagé au titulaire du poste + cache global invalidé (LOW-02)
        UUID tiersId = UUID.randomUUID();
        when(utilsService.getCurrentUserIdOrNull()).thenReturn(tiersId);
        when(affProfilRepo.findByUtilisateurIdAndActifTrue(tiersId)).thenReturn(List.of());
        when(affPosteRepo.findByEmployeUtilisateurIdAndStatut(tiersId, StatutAffectation.ACTIF)).thenReturn(List.of());
        when(affProfilRepo.findByProfilIdAndActifTrue(profilId)).thenReturn(List.of());
        when(profilRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        PosteEntity poste = new PosteEntity();
        poste.setId(posteId);
        poste.setCodePoste("POSTE_CI");
        UtilisateurEntity titulaire = UtilisateurEntity.builder()
                .id(UUID.randomUUID()).username("chef.ci").mfaActive(false).actif(true).build();
        EmployeEntity emp = new EmployeEntity();
        emp.setUtilisateur(titulaire);
        AffectationPosteEntity affPoste = new AffectationPosteEntity();
        affPoste.setPoste(poste);
        affPoste.setEmploye(emp);

        when(profilPosteRepo.findByProfilId(profilId)).thenReturn(List.of(
                ProfilPosteEntity.builder().posteId(posteId).profil(existant).build()
        ));
        when(posteRepo.findById(posteId)).thenReturn(Optional.of(poste));
        when(profilPosteRepo.findByPosteId(posteId)).thenReturn(List.of());
        when(affPosteRepo.findByPosteIdAndStatut(posteId, StatutAffectation.ACTIF)).thenReturn(List.of(affPoste));
        when(affProfilRepo.findByUtilisateurIdAndActifTrue(titulaire.getId())).thenReturn(List.of());
        when(affPosteRepo.findByEmployeUtilisateurIdAndStatut(titulaire.getId(), StatutAffectation.ACTIF)).thenReturn(List.of());
        when(enginePort.resolveEffectivePermissions(titulaire.getId())).thenReturn(Set.of());

        iam.creerOuMettreAJourProfil(modif);
        assertTrue(titulaire.isMfaActive(), "Le MFA doit être propagé aux titulaires de postes rattachés");
        verify(enginePort, atLeastOnce()).evictAuthCache(null);
    }

    @Test
    @DisplayName("HIGH-01 : règle SoD passe par workflow et interdit la rétrogradation d'une règle socle ou bloquante")
    void regleSodPasseParWorkflowEtBloqueRetrogradation() {
        RegleSodRepository regleRepo = mock(RegleSodRepository.class);
        IamGouvernanceService iam = new IamGouvernanceService(
                null, null, regleRepo, null, null, null, null, null, null
        );
        RegleSodEntity socle = RegleSodEntity.builder()
                .id(UUID.randomUUID()).codeRegle("SOD-REF-001").libelle("Incompatibilité")
                .elementA("CREATE_EXPRESSION").elementB("VALIDATE_EXPRESSION").bloquant(true).socle(true).actif(true).build();
        when(regleRepo.findByCodeRegleIgnoreCase("SOD-REF-001")).thenReturn(Optional.of(socle));

        RegleSodEntity tentativeDesactivation = RegleSodEntity.builder()
                .codeRegle("SOD-REF-001").libelle("Incompatibilité")
                .elementA("CREATE_EXPRESSION").elementB("VALIDATE_EXPRESSION").bloquant(false).build();
        assertThrows(ConflitMetierException.class, () -> iam.controlerRegleSod(tentativeDesactivation));

        // Workflow Maker-Checker sur une nouvelle règle SoD bloquante
        IamGouvernanceService iamMock = mock(IamGouvernanceService.class);
        MakerCheckerRequestJpaRepo demandes = mock(MakerCheckerRequestJpaRepo.class);
        WorkflowService workflowService = mock(WorkflowService.class);
        UtilsService utilsService = mock(UtilsService.class);
        UserRepository utilisateurs = mock(UserRepository.class);
        ProfilsSousControle controle = new ProfilsSousControle(
                iamMock,
                new CircuitReferentielBudgetaire(demandes, workflowService, utilsService, utilisateurs, HORLOGE),
                demandes, utilisateurs, mock(PosteRepository.class), mock(ProfilFonctionnelRepository.class), mock(RegleSodRepository.class), utilsService, HORLOGE,
                new ControleCreation(demandes, mock(WorkflowOperationEnAttenteRepository.class)),
                new RegleCreationProfilCompte(iamMock), new RegleCreationProfilPoste(iamMock, mock(ProfilPosteRepository.class)),
                new RegleCreationProfilFonctionnel(iamMock, mock(ProfilFonctionnelRepository.class)),
                new RegleCreationRegleSod(iamMock, mock(RegleSodRepository.class))
        );

        UUID requestId = UUID.randomUUID();
        when(iamMock.controlerRegleSod(any())).thenReturn(Optional.empty());
        when(demandes.findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(any(), eq(MakerCheckerEntityName.REGLE_SOD), eq(MakerCheckerStatus.PENDING)))
                .thenReturn(List.of());
        when(workflowService.submitChange(eq(MakerCheckerEntityName.REGLE_SOD), any(), any(), eq(MakerCheckerOperationType.CREATE), any(), any()))
                .thenReturn(requestId);

        DemandeRegleSodRequest reqSod = new DemandeRegleSodRequest(
                null, "Séparation IAM", "PERMISSION_VS_PERMISSION",
                "INIT_UPDATE_USER", "VALIDATE_OR_REJECT_USER", "RG-SEC-01", "Auto-validation IAM", true, null
        );
        SubmissionOutput out = controle.demanderRegleSod(reqSod);
        assertEquals(requestId, out.requestId());
        verify(iamMock, never()).creerRegleSod(any());
    }

    @Test
    @DisplayName("HIGH-02 : createKeycloakUser pose le mot de passe initial reçu, provisoire (temporary=true)")
    void keycloakCreateUserSetsTemporaryPasswordTrue() {
        Keycloak keycloak = mock(Keycloak.class);
        RealmResource realmResource = mock(RealmResource.class);
        UsersResource usersResource = mock(UsersResource.class);
        Response response = mock(Response.class);

        UUID kcUserId = UUID.randomUUID();
        when(keycloak.realm("sodepa")).thenReturn(realmResource);
        when(realmResource.users()).thenReturn(usersResource);
        when(usersResource.create(any(UserRepresentation.class))).thenReturn(response);
        when(response.getStatus()).thenReturn(201);
        when(response.getLocation()).thenReturn(URI.create("http://keycloak/admin/realms/sodepa/users/" + kcUserId));

        AuthenticationAdapter adapter = new AuthenticationAdapter(keycloak, mock(RestTemplate.class));
        ReflectionTestUtils.setField(adapter, "realm", "sodepa");

        UUID created = adapter.createKeycloakUser(UUID.randomUUID(), "j.dupont", "j.dupont@sodepa.cm", "Jean", "Dupont", true,
                MotDePasseInitial.provisoire("Propre#Au#Compte7"));
        assertEquals(kcUserId, created);

        ArgumentCaptor<UserRepresentation> captor = ArgumentCaptor.forClass(UserRepresentation.class);
        verify(usersResource).create(captor.capture());
        assertNotNull(captor.getValue().getCredentials());
        assertEquals(1, captor.getValue().getCredentials().size());
        assertTrue(Boolean.TRUE.equals(captor.getValue().getCredentials().get(0).isTemporary()),
                "Le mot de passe initial Keycloak doit être temporaire (temporary=true)");
        // #219 : le mot de passe est celui du compte, plus un mot de passe commun.
        assertEquals("Propre#Au#Compte7", captor.getValue().getCredentials().get(0).getValue());
    }

    @Test
    @DisplayName("MED-03 : application.yml borne explicitement max-page-size et multipart")
    void applicationYmlDeclaresPageableAndMultipartLimits() throws Exception {
        String yml = Files.readString(Path.of("src/main/resources/application.yml"));
        // #221 : les plafonds viennent de l'environnement, les valeurs de #218 restent les défauts.
        assertTrue(yml.contains("default-page-size: ${PAGE_DEFAULT_SIZE:20}"), "default-page-size doit lire PAGE_DEFAULT_SIZE (20 par défaut)");
        assertTrue(yml.contains("max-page-size: ${PAGE_MAX_SIZE:100}"), "max-page-size doit lire PAGE_MAX_SIZE (100 par défaut)");
        assertTrue(yml.contains("max-file-size: ${MULTIPART_MAX_FILE_SIZE:20MB}"), "max-file-size doit lire MULTIPART_MAX_FILE_SIZE (20MB par défaut)");
        assertTrue(yml.contains("max-request-size: ${MULTIPART_MAX_REQUEST_SIZE:25MB}"), "max-request-size doit lire MULTIPART_MAX_REQUEST_SIZE (25MB par défaut)");
        Path fichierEnv = Files.exists(Path.of(".env")) ? Path.of(".env") : Path.of(".env.example");
        String exemple = Files.readString(fichierEnv);
        for (String variable : List.of("PAGE_DEFAULT_SIZE", "PAGE_MAX_SIZE", "MULTIPART_MAX_FILE_SIZE", "MULTIPART_MAX_REQUEST_SIZE")) {
            assertTrue(exemple.contains(variable + "="), variable + " doit figurer dans " + fichierEnv.getFileName());
        }
    }

    private static UserData userData(UUID id) {
        return new UserData("u-" + id.toString().substring(0, 6), "User", id.toString(),
                Set.of(), "u@sodepa.cm", Set.of(Permissions.VALIDATE_OR_REJECT_USER), "s", "jwt", "iam", Set.of(), false);
    }
}
