package com.sodepa.erp.security;

import com.sodepa.erp.audit.infrastructure.repo.ClickHouseManager;
import com.sodepa.erp.audit.infrastructure.repo.DuckDbAuditManager;
import com.sodepa.erp.audit.application.AuditConsultationService;
import com.sodepa.erp.audit.presentation.rest.AuditRestController;
import com.sodepa.erp.authorisation.application.IamGouvernanceService;
import com.sodepa.erp.authorisation.infrastructure.entities.AffectationProfilUtilisateurEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.RegleSodEntity;
import com.sodepa.erp.authorisation.infrastructure.repo.AffectationProfilUtilisateurRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilFonctionnelRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilPosteRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.RegleSodRepository;
import com.sodepa.erp.authorisation.infrastructure.seeder.Ref05Ref06Ref07Seeder;
import com.sodepa.erp.configuration.FilterBaseMethod;
import com.sodepa.erp.organigramme.infrastructure.repo.AffectationPosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.DelegationPouvoirRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.DerogationPermissionRepository;
import com.sodepa.erp.share.*;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AccessControlMigrationTest {

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("FilterBaseMethod n'injecte aucun ROLE_* depuis Keycloak, username admin_maker ou poste DG/DRH")
    void filterBaseMethodShouldOnlyGrantDatabasePermissions() {
        UUID userId = UUID.randomUUID();
        JwtDecoder jwtDecoder = mock(JwtDecoder.class);
        UserManagementEnginePort enginePort = mock(UserManagementEnginePort.class);

        Jwt jwt = new Jwt(
                "tok",
                Instant.now(),
                Instant.now().plusSeconds(3600),
                Map.of("alg", "RS256"),
                Map.of(
                        GlobalConstants.USER_ID, userId.toString(),
                        GlobalConstants.PREFERENCE_USERNAME, "admin_maker",
                        "sub", "kc-sub-1",
                        "sid", "sid-1",
                        "realm_access", Map.of("roles", List.of("ADMIN", "DG", "DAF", "SUPER_ADMIN"))
                )
        );
        when(jwtDecoder.decode("tok")).thenReturn(jwt);

        UserOutput userOutput = UserOutput.builder()
                .id(userId)
                .username("admin_maker")
                .nom("Maker")
                .prenom("Admin")
                .email("admin.maker@sodepa.cm")
                .actif(true)
                .telephones(Set.of())
                .permissions(Set.of(Permissions.SYSTEM_CONFIG, Permissions.SYSTEM_MONITORING))
                .build();
        Set<PosteDto> postes = Set.of(
                new PosteDto(UUID.randomUUID(), "POSTE_DG", "Directeur Général", null, null, null, null, null, null, Set.of()),
                new PosteDto(UUID.randomUUID(), "POSTE_ASSISTANT_DRH", "Assistant DRH", null, null, null, null, null, null, Set.of())
        );
        when(enginePort.resolveAuthContext(userId)).thenReturn(new UserManagementEnginePort.AuthContext(userOutput, postes));

        FilterBaseMethod filter = new FilterBaseMethod(jwtDecoder, enginePort);
        filter.authenticateWithJwt("tok");

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(auth);
        Set<String> authorities = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());

        assertEquals(Set.of("SYSTEM_CONFIG", "SYSTEM_MONITORING"), authorities);
        assertTrue(authorities.stream().noneMatch(a -> a.startsWith("ROLE_")));
        UserData ud = ((CurrentUserAuthenticationToken) auth).getUserData().orElseThrow();
        assertFalse(ud.isAdmin());
    }

    @Test
    @DisplayName("UtilsService ne laisse plus passer admin_maker ni POSTE_DG sans la permission explicite")
    void utilsServiceShouldRejectWithoutExplicitPermission() {
        UtilsService utilsService = new UtilsService();
        UserData adminWithoutPerm = new UserData(
                "admin_maker", "Admin Maker", UUID.randomUUID().toString(),
                Set.of(), "admin@sodepa.cm", Set.of(Permissions.VIEW_DOCUMENT_GED),
                "sid", "jwt", "iam", Set.of(), true
        );
        SecurityContextHolder.getContext().setAuthentication(
                new CurrentUserAuthenticationToken("admin_maker", "jwt", List.of(), adminWithoutPerm)
        );

        assertFalse(utilsService.isAdmin());
        assertThrows(AccesRefuseException.class, () -> utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_BANK_INFO));
        assertThrows(AccesRefuseException.class, () -> utilsService.hasAnyPermission(Permissions.VALIDATE_OR_REJECT_BANK_INFO, Permissions.SYSTEM_CONFIG));
        assertDoesNotThrow(() -> utilsService.hasPermission(Permissions.VIEW_DOCUMENT_GED));
    }

    @Test
    @DisplayName("UserManagementEngine résout les profils fonctionnels y compris pour admin_maker")
    void userManagementEngineShouldResolveProfilesForAdminMaker() {
        UUID userId = UUID.randomUUID();
        UserRepository userRepo = mock(UserRepository.class);
        AffectationPosteRepository affPosteRepo = mock(AffectationPosteRepository.class);
        DelegationPouvoirRepository delRepo = mock(DelegationPouvoirRepository.class);
        DerogationPermissionRepository derRepo = mock(DerogationPermissionRepository.class);
        AffectationProfilUtilisateurRepository affProfilRepo = mock(AffectationProfilUtilisateurRepository.class);

        UtilisateurEntity adminMaker = UtilisateurEntity.builder()
                .id(userId)
                .username("admin_maker")
                .actif(true)
                .natureCompte(NatureCompte.HORS_EMPLOYE)
                .build();
        when(userRepo.findById(userId)).thenReturn(Optional.of(adminMaker));
        when(affPosteRepo.findByEmployeUtilisateurId(userId)).thenReturn(List.of());
        when(delRepo.findByDelegataireIdAndStatut(eq(userId), any())).thenReturn(List.of());
        when(derRepo.findByUtilisateurIdAndStatut(eq(userId), any())).thenReturn(List.of());

        ProfilFonctionnelEntity profilAdmin = ProfilFonctionnelEntity.builder()
                .code("PROFIL_ADMIN_TECHNIQUE_CI")
                .actif(true)
                .permissions(Set.of(Permissions.SYSTEM_MONITORING, Permissions.AUDIT_GLOBAL_READ))
                .build();
        when(affProfilRepo.findByUtilisateurIdAndActifTrue(userId)).thenReturn(List.of(
                AffectationProfilUtilisateurEntity.builder()
                        .utilisateurId(userId)
                        .profil(profilAdmin)
                        .dateDebut(LocalDate.now().minusDays(1))
                        .actif(true)
                        .build()
        ));

        UserManagementEngine engine = new UserManagementEngine(
                userRepo, mock(FileStorageService.class), affPosteRepo, delRepo, derRepo
        );
        ReflectionTestUtils.setField(engine, "affectationProfilRepository", affProfilRepo);

        Set<Permissions> resolved = engine.resolveEffectivePermissions(userId);
        assertTrue(resolved.contains(Permissions.SYSTEM_MONITORING));
        assertTrue(resolved.contains(Permissions.AUDIT_GLOBAL_READ));
    }

    @Test
    @DisplayName("AuditRestController exige une permission d'audit même pour admin_maker")
    void auditRestControllerShouldEnforcePermissionNotUsername() {
        UtilsService utilsService = new UtilsService();
        ClickHouseManager ch = mock(ClickHouseManager.class);
        when(ch.listActivities(10)).thenReturn(List.of());
        AuditRestController controller = new AuditRestController(
                new AuditConsultationService(mock(DuckDbAuditManager.class), ch, utilsService));

        UserData adminSansDroit = new UserData(
                "admin_maker", "Admin", UUID.randomUUID().toString(),
                Set.of(), "a@sodepa.cm", Set.of(), "s", "jwt", "iam", Set.of(), false
        );
        SecurityContextHolder.getContext().setAuthentication(
                new CurrentUserAuthenticationToken("admin_maker", "jwt", List.of(), adminSansDroit)
        );
        assertThrows(AccesRefuseException.class, () -> controller.getClickHouseActivities(10));

        UserData auditeur = new UserData(
                "auditeur", "Auditeur", UUID.randomUUID().toString(),
                Set.of(), "aud@sodepa.cm", Set.of(Permissions.AUDIT_GLOBAL_READ), "s", "jwt", "iam", Set.of(), false
        );
        SecurityContextHolder.getContext().setAuthentication(
                new CurrentUserAuthenticationToken("auditeur", "jwt", List.of(), auditeur)
        );
        assertEquals(200, controller.getClickHouseActivities(10).getStatusCode().value());
    }

    @Test
    @DisplayName("Ref05Ref06Ref07Seeder crée des profils DG/DAF/DRH/Admin strictement conformes à la matrice SoD")
    void seededProfilesShouldSatisfySodMatrix() {
        ProfilFonctionnelRepository profilRepo = mock(ProfilFonctionnelRepository.class);
        RegleSodRepository regleRepo = mock(RegleSodRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        AffectationProfilUtilisateurRepository affRepo = mock(AffectationProfilUtilisateurRepository.class);

        List<RegleSodEntity> seededRules = new ArrayList<>();
        List<ProfilFonctionnelEntity> seededProfiles = new ArrayList<>();

        when(regleRepo.count()).thenReturn(0L);
        when(regleRepo.saveAll(any())).thenAnswer(inv -> {
            List<RegleSodEntity> list = inv.getArgument(0);
            seededRules.addAll(list);
            return list;
        });
        when(regleRepo.save(any())).thenAnswer(inv -> {
            RegleSodEntity regle = inv.getArgument(0);
            seededRules.add(regle);
            return regle;
        });
        when(regleRepo.findByActifTrueOrderByCodeRegleAsc()).thenAnswer(inv -> seededRules);
        when(profilRepo.findByCodeIgnoreCase(any())).thenReturn(Optional.empty());
        when(profilRepo.save(any())).thenAnswer(inv -> {
            ProfilFonctionnelEntity p = inv.getArgument(0);
            seededProfiles.add(p);
            return p;
        });
        PosteRepository posteRepo = mock(PosteRepository.class);
        when(posteRepo.findByCodePoste(any())).thenReturn(Optional.empty());

        IamGouvernanceService iam = new IamGouvernanceService(profilRepo, affRepo, regleRepo, userRepo, null, null,
                mock(ProfilPosteRepository.class), posteRepo, mock(AffectationPosteRepository.class));
        Ref05Ref06Ref07Seeder seeder = new Ref05Ref06Ref07Seeder(profilRepo, regleRepo, posteRepo, iam);
        seeder.run();

        Set<String> codes = seededProfiles.stream().map(ProfilFonctionnelEntity::getCode).collect(Collectors.toSet());
        assertTrue(codes.containsAll(Set.of("PROFIL_DG", "PROFIL_DAF_VALIDATION", "PROFIL_DRH", "PROFIL_ADMIN_TECHNIQUE_CI")));

        for (ProfilFonctionnelEntity p : seededProfiles) {
            Set<String> perms = p.getPermissions().stream().map(Enum::name).collect(Collectors.toSet());
            assertDoesNotThrow(
                    () -> iam.verifierConformiteMatriceSod("PROFIL:" + p.getCode(), Set.of(p.getCode()), perms),
                    "Conflit SoD inattendu dans le profil seedé " + p.getCode()
            );
        }

        // Double signature des régies : chaque signature dans son profil, et leur cumul refusé.
        ProfilFonctionnelEntity dg = seededProfiles.stream().filter(p -> "PROFIL_DG".equals(p.getCode())).findFirst().orElseThrow();
        ProfilFonctionnelEntity daf = seededProfiles.stream().filter(p -> "PROFIL_DAF_VALIDATION".equals(p.getCode())).findFirst().orElseThrow();
        assertTrue(dg.getPermissions().contains(Permissions.SIGNER_DG_APPROVISIONNEMENT));
        assertFalse(dg.getPermissions().contains(Permissions.SIGNER_DAF_APPROVISIONNEMENT));
        assertTrue(daf.getPermissions().contains(Permissions.SIGNER_DAF_APPROVISIONNEMENT));
        assertFalse(daf.getPermissions().contains(Permissions.SIGNER_DG_APPROVISIONNEMENT));
        assertTrue(seededRules.stream().anyMatch(r -> "SOD-TRE-001".equals(r.getCodeRegle()) && r.isSocle()),
                "SOD-TRE-001 est une règle socle (#223)");
        assertTrue(seededRules.stream().filter(r -> r.getCodeRegle().startsWith("SOD-REF-")).allMatch(r -> r.isSocle()),
                "les règles SOD-REF sont socles (#221)");
        assertThrows(ConflitMetierException.class, () -> iam.verifierConformiteMatriceSod("UTILISATEUR:cumul", Set.of(),
                Set.of(Permissions.SIGNER_DAF_APPROVISIONNEMENT.name(), Permissions.SIGNER_DG_APPROVISIONNEMENT.name())));
    }

    @Test
    @DisplayName("Aucun @PreAuthorize dans src/main/java n'utilise hasRole/hasAnyRole et toute autorité correspond à Permissions")
    void allPreAuthorizeAnnotationsMustUseValidDatabasePermissionsOnly() throws Exception {
        java.nio.file.Path mainSrc = java.nio.file.Paths.get("src", "main", "java");
        Set<String> validPermissions = Arrays.stream(Permissions.values())
                .map(Enum::name)
                .collect(Collectors.toSet());
        java.util.regex.Pattern preAuthPattern = java.util.regex.Pattern.compile("@PreAuthorize\\(\"([^\"]+)\"\\)");
        java.util.regex.Pattern quotedTokenPattern = java.util.regex.Pattern.compile("'([A-Z0-9_]+)'");

        List<String> violations = new ArrayList<>();
        int checkedAnnotations = 0;

        try (var stream = java.nio.file.Files.walk(mainSrc)) {
            List<java.nio.file.Path> javaFiles = stream
                    .filter(p -> p.toString().endsWith(".java"))
                    .toList();
            for (java.nio.file.Path file : javaFiles) {
                String content = java.nio.file.Files.readString(file);
                java.util.regex.Matcher m = preAuthPattern.matcher(content);
                while (m.find()) {
                    checkedAnnotations++;
                    String expr = m.group(1);
                    if (expr.contains("hasRole(") || expr.contains("hasAnyRole(")) {
                        violations.add(mainSrc.relativize(file) + " -> rôle interdit dans @PreAuthorize: " + expr);
                    }
                    java.util.regex.Matcher tok = quotedTokenPattern.matcher(expr);
                    while (tok.find()) {
                        String permName = tok.group(1);
                        if (!validPermissions.contains(permName)) {
                            violations.add(mainSrc.relativize(file) + " -> permission inconnue '" + permName + "' dans: " + expr);
                        }
                    }
                }
            }
        }

        assertTrue(checkedAnnotations >= 90, "Attendu au moins 90 annotations @PreAuthorize analysées, trouvé: " + checkedAnnotations);
        assertTrue(violations.isEmpty(), "Violations @PreAuthorize détectées:\n" + String.join("\n", violations));
    }

    @Test
    @DisplayName("WorkflowCompletionOrchestrator refuse l'auto-validation Maker == Checker sans fallback UUID")
    void workflowOrchestratorShouldRejectSelfApprovalMakerEqualsChecker() {
        UUID makerId = UUID.randomUUID();
        com.sodepa.erp.workflow.application.WorkflowCompletionOrchestrator orchestrator =
                new com.sodepa.erp.workflow.application.WorkflowCompletionOrchestrator();
        com.sodepa.erp.comptabilite.generale.infrastructure.adapter.BankAdapter bankAdapter =
                mock(com.sodepa.erp.comptabilite.generale.infrastructure.adapter.BankAdapter.class);
        ReflectionTestUtils.setField(orchestrator, "bankAdapter", bankAdapter);

        MakerCheckerRequestEntity req = new MakerCheckerRequestEntity();
        req.setId(UUID.randomUUID());
        req.setEntityName(MakerCheckerEntityName.BANQUE);
        req.setMakerId(makerId.toString());
        req.setStatus(MakerCheckerStatus.PENDING);

        assertThrows(AccesRefuseException.class, () ->
                orchestrator.executeMakerCheckerDecision(req, MakerCheckerStatus.ACCEPTED, "ok", makerId));
        verifyNoInteractions(bankAdapter);
    }

    @Test
    @DisplayName("WorkflowCompletionOrchestrator propage AccesRefuseException et n'élève jamais vers ROLE_ADMIN")
    void workflowOrchestratorShouldPropagateAccesRefuseAndUseRealPermissions() {
        UUID makerId = UUID.randomUUID();
        UUID validatorId = UUID.randomUUID();

        com.sodepa.erp.workflow.application.WorkflowCompletionOrchestrator orchestrator =
                new com.sodepa.erp.workflow.application.WorkflowCompletionOrchestrator();
        UserManagementEnginePort enginePort = mock(UserManagementEnginePort.class);
        com.sodepa.erp.comptabilite.generale.infrastructure.adapter.BankAdapter bankAdapter =
                mock(com.sodepa.erp.comptabilite.generale.infrastructure.adapter.BankAdapter.class);
        ReflectionTestUtils.setField(orchestrator, "userManagementEnginePort", enginePort);
        ReflectionTestUtils.setField(orchestrator, "bankAdapter", bankAdapter);

        UserOutput validatorOutput = UserOutput.builder()
                .id(validatorId)
                .username("desire.wetjeng")
                .nom("WETJENG")
                .prenom("Désiré")
                .email("desire.wetjeng@sodepa.cm")
                .actif(true)
                .telephones(Set.of())
                .permissions(Set.of(Permissions.VIEW_DOCUMENT_GED))
                .build();
        when(enginePort.resolveAuthContext(validatorId))
                .thenReturn(new UserManagementEnginePort.AuthContext(validatorOutput, Set.of()));

        UtilsService realUtils = new UtilsService();
        doAnswer(inv -> {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            assertNotNull(auth);
            assertEquals("desire.wetjeng", auth.getName());
            assertTrue(auth.getAuthorities().stream().noneMatch(a -> a.getAuthority().startsWith("ROLE_")));
            assertEquals(Set.of("VIEW_DOCUMENT_GED"),
                    auth.getAuthorities().stream().map(GrantedAuthority::getAuthority).collect(Collectors.toSet()));
            realUtils.hasPermission(Permissions.VALIDATE_OR_REJECT_COMPTE);
            return null;
        }).when(bankAdapter).validateOrReject(any());

        MakerCheckerRequestEntity req = new MakerCheckerRequestEntity();
        req.setId(UUID.randomUUID());
        req.setEntityName(MakerCheckerEntityName.BANQUE);
        req.setMakerId(makerId.toString());
        req.setStatus(MakerCheckerStatus.PENDING);

        assertThrows(AccesRefuseException.class, () ->
                orchestrator.executeMakerCheckerDecision(req, MakerCheckerStatus.ACCEPTED, "ok", validatorId));
        assertNull(SecurityContextHolder.getContext().getAuthentication(), "Le contexte de sécurité doit être restauré");
    }

    @Test
    @DisplayName("WorkflowCompletionOrchestrator exécute la finalisation sous l'identité réelle d'un valideur habilité")
    void workflowOrchestratorShouldRunUnderRealValidatorIdentityWhenAuthorized() {
        UUID makerId = UUID.randomUUID();
        UUID validatorId = UUID.randomUUID();

        com.sodepa.erp.workflow.application.WorkflowCompletionOrchestrator orchestrator =
                new com.sodepa.erp.workflow.application.WorkflowCompletionOrchestrator();
        UserManagementEnginePort enginePort = mock(UserManagementEnginePort.class);
        com.sodepa.erp.comptabilite.generale.infrastructure.adapter.BankAdapter bankAdapter =
                mock(com.sodepa.erp.comptabilite.generale.infrastructure.adapter.BankAdapter.class);
        ReflectionTestUtils.setField(orchestrator, "userManagementEnginePort", enginePort);
        ReflectionTestUtils.setField(orchestrator, "bankAdapter", bankAdapter);

        UserOutput dgOutput = UserOutput.builder()
                .id(validatorId)
                .username("denis.koulagna")
                .nom("KOULAGNA")
                .prenom("Denis")
                .email("denis.koulagna@sodepa.cm")
                .actif(true)
                .telephones(Set.of())
                .permissions(Set.of(Permissions.VALIDATE_OR_REJECT_COMPTE, Permissions.WORKFLOW_DECISION))
                .build();
        when(enginePort.resolveAuthContext(validatorId))
                .thenReturn(new UserManagementEnginePort.AuthContext(dgOutput, Set.of()));

        UtilsService realUtils = new UtilsService();
        doAnswer(inv -> {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            assertInstanceOf(CurrentUserAuthenticationToken.class, auth);
            UserData ud = ((CurrentUserAuthenticationToken) auth).getUserData().orElseThrow();
            assertEquals(validatorId.toString(), ud.userId());
            assertEquals("denis.koulagna", ud.username());
            assertFalse(ud.isAdmin());
            realUtils.hasPermission(Permissions.VALIDATE_OR_REJECT_COMPTE);
            return null;
        }).when(bankAdapter).validateOrReject(any());

        MakerCheckerRequestEntity req = new MakerCheckerRequestEntity();
        req.setId(UUID.randomUUID());
        req.setEntityName(MakerCheckerEntityName.BANQUE);
        req.setMakerId(makerId.toString());
        req.setStatus(MakerCheckerStatus.PENDING);

        assertDoesNotThrow(() ->
                orchestrator.executeMakerCheckerDecision(req, MakerCheckerStatus.ACCEPTED, "Approuvé DG", validatorId));
        verify(bankAdapter, times(1)).validateOrReject(any());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    @DisplayName("GET /api/permissions expose exhaustivement toutes les constantes de Permissions avec métadonnées")
    void permissionCatalogShouldExposeAllPermissionsWithMetadata() {
        com.sodepa.erp.authorisation.application.PermissionCatalogService service =
                new com.sodepa.erp.authorisation.application.PermissionCatalogService();
        com.sodepa.erp.authorisation.presentation.rest.PermissionCatalogRestController controller =
                new com.sodepa.erp.authorisation.presentation.rest.PermissionCatalogRestController(service);

        var response = controller.listerPermissions(null);
        assertEquals(200, response.getStatusCode().value());
        var all = response.getBody();
        assertNotNull(all);
        assertEquals(Permissions.values().length, all.size());

        Set<Permissions> codes = new HashSet<>();
        for (var item : all) {
            assertTrue(codes.add(item.code()), "Permission dupliquée dans le catalogue: " + item.code());
            assertNotNull(item.domaine(), "Domaine absent pour " + item.code());
            assertFalse(item.domaineLibelle().isBlank(), "Libellé de domaine vide pour " + item.code());
            assertFalse(item.description().isBlank(), "Description vide pour " + item.code());
        }

        var systemOnly = controller.listerPermissions(com.sodepa.erp.utils.DomainePermission.SYSTEME).getBody();
        assertNotNull(systemOnly);
        assertEquals(Set.of(Permissions.SYSTEM_CONFIG, Permissions.SYSTEM_MONITORING, Permissions.AUDIT_GLOBAL_READ),
                systemOnly.stream().map(com.sodepa.erp.authorisation.application.PermissionCatalogService.PermissionDescriptor::code)
                        .collect(Collectors.toSet()));

        var grouped = controller.listerPermissionsParDomaine().getBody();
        assertNotNull(grouped);
        int groupedTotal = grouped.stream().mapToInt(g -> g.permissions().size()).sum();
        assertEquals(Permissions.values().length, groupedTotal);
    }

    @Test
    @DisplayName("Garde-fou couverture : aucun code applicatif ne réintroduit ROLE_ADMIN/DG/DAF/DRH/WORKFLOW_ORCHESTRATOR")
    void noBusinessCodeShouldReferenceLegacyHardcodedRoles() throws Exception {
        java.nio.file.Path mainSrc = java.nio.file.Paths.get("src", "main", "java");
        Set<String> allowlistedFiles = Set.of(
                // Seeders de données de démo uniquement (exécution au démarrage dev)
                "CompteSeeder.java",
                "TestDataSeeder.java",
                // Documentation / métadonnées d'assignation workflow (Stratégie ROLE_KEYCLOAK)
                "StrategieAssignation.java",
                "WorkflowDefinitionEntity.java",
                "WorkflowEtapeActeurDefinitionEntity.java",
                "WorkflowSeeder.java"
        );
        List<String> forbiddenTokens = List.of(
                "\"ROLE_ADMIN\"",
                "\"ROLE_SUPER_ADMIN\"",
                "\"ROLE_DG\"",
                "\"ROLE_DAF\"",
                "\"ROLE_DRH\"",
                "\"ROLE_WORKFLOW_ORCHESTRATOR\"",
                "hasAnyRoleOrPermission",
                "ORCHESTRATOR_FALLBACK_CHECKER_ID"
        );

        List<String> violations = new ArrayList<>();
        try (var stream = java.nio.file.Files.walk(mainSrc)) {
            for (java.nio.file.Path file : stream.filter(p -> p.toString().endsWith(".java")).toList()) {
                String fileName = file.getFileName().toString();
                if (allowlistedFiles.contains(fileName)) {
                    continue;
                }
                String content = java.nio.file.Files.readString(file);
                for (String token : forbiddenTokens) {
                    if (content.contains(token)) {
                        violations.add(mainSrc.relativize(file) + " contient le jeton interdit " + token);
                    }
                }
            }
        }
        assertTrue(violations.isEmpty(), "Violations de garde-fou sécurité:\n" + String.join("\n", violations));
    }

    @Test
    @DisplayName("SEC-02/03/05 : DuckDB SQL libre bloqué, traversée de clé MinIO rejetée et MDC nettoyé après filtre JWT")
    void securityAuditHardeningFixesShouldHold() throws Exception {
        // SEC-03 : requêtes SQL libres DuckDB désactivées
        DuckDbAuditManager duckDb = new DuckDbAuditManager();
        assertThrows(UnsupportedOperationException.class, () -> duckDb.executeAnalyticalQuery("SELECT 1"));

        // SEC-02 : traversée de clé MinIO rejetée
        MinioServiceImpl minio = new MinioServiceImpl(mock(io.minio.MinioClient.class), new com.sodepa.erp.configuration.MinioProperties());
        assertThrows(IllegalArgumentException.class, () -> minio.downloadFile("../secret.pdf"));
        assertThrows(IllegalArgumentException.class, () -> minio.deleteFile("/leading/slash.pdf"));
        assertThrows(IllegalArgumentException.class, () -> minio.getFileUrl("a\\b.pdf", java.time.Duration.ofMinutes(5)));

        // SEC-05 : MDC nettoyé en fin de requête dans JwtAuthenticationFilter
        FilterBaseMethod mockFilterBase = mock(FilterBaseMethod.class);
        doAnswer(inv -> {
            org.slf4j.MDC.put("userId", "u-123");
            org.slf4j.MDC.put("username", "denis.koulagna");
            return null;
        }).when(mockFilterBase).authenticateWithJwt("valid-jwt");

        com.sodepa.erp.configuration.JwtAuthenticationFilter filter =
                new com.sodepa.erp.configuration.JwtAuthenticationFilter(mockFilterBase);
        org.springframework.mock.web.MockHttpServletRequest req =
                new org.springframework.mock.web.MockHttpServletRequest("GET", "/api/permissions");
        req.addHeader("X-Correlation-Id", "corr-1");
        req.addHeader("Authorization", "Bearer valid-jwt");
        org.springframework.mock.web.MockHttpServletResponse res =
                new org.springframework.mock.web.MockHttpServletResponse();
        jakarta.servlet.FilterChain chain = mock(jakarta.servlet.FilterChain.class);

        filter.doFilter(req, res, chain);
        assertNull(org.slf4j.MDC.get("userId"), "MDC userId doit être purgé en fin de requête");
        assertNull(org.slf4j.MDC.get("username"), "MDC username doit être purgé en fin de requête");
    }

    @Test
    @DisplayName("SEC-04 : FileUploadSecurityValidator valide les magic bytes, bloque les faux PDF/EXE/SVG et calcule SHA-256 en streaming")
    void fileUploadSecurityValidatorShouldEnforceMagicBytesAndSize() throws Exception {
        var validPdf = new org.springframework.mock.web.MockMultipartFile(
                "file", "facture.pdf", "text/html", "%PDF-1.7\n%demo".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertEquals("application/pdf", FileUploadSecurityValidator.validateAndDetectContentType(validPdf, "pdf"));

        var validPng = new org.springframework.mock.web.MockMultipartFile(
                "file", "logo.png", "application/octet-stream",
                new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00});
        assertEquals("image/png", FileUploadSecurityValidator.validateAndDetectContentType(validPng, "png"));

        // Exécutable PE (MZ) renommé en .pdf -> rejeté
        var fakeExeAsPdf = new org.springframework.mock.web.MockMultipartFile(
                "file", "facture.pdf", "application/pdf", new byte[]{0x4D, 0x5A, (byte) 0x90, 0x00});
        assertThrows(IllegalArgumentException.class,
                () -> FileUploadSecurityValidator.validateAndDetectContentType(fakeExeAsPdf, "pdf"));

        // SVG/HTML actif renommé en .txt ou .png -> rejeté
        var svgAsTxt = new org.springframework.mock.web.MockMultipartFile(
                "file", "note.txt", "text/plain", "<svg onload=alert(1)>".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertThrows(IllegalArgumentException.class,
                () -> FileUploadSecurityValidator.validateAndDetectContentType(svgAsTxt, "txt"));

        // PNG renommé en .pdf -> incohérence magic bytes/extension rejetée
        assertThrows(IllegalArgumentException.class,
                () -> FileUploadSecurityValidator.validateAndDetectContentType(validPng, "pdf"));

        // Streaming SHA-256 + contrôle de plafond
        var hashRes = FileUploadSecurityValidator.computeSha256Streaming(
                new java.io.ByteArrayInputStream("sodepa".getBytes(java.nio.charset.StandardCharsets.UTF_8)), 1024);
        assertEquals(6L, hashRes.sizeBytes());
        assertEquals(64, hashRes.sha256Hex().length());
        assertThrows(IllegalArgumentException.class, () ->
                FileUploadSecurityValidator.computeSha256Streaming(
                        new java.io.ByteArrayInputStream("sodepa".getBytes(java.nio.charset.StandardCharsets.UTF_8)), 3));
    }
}
