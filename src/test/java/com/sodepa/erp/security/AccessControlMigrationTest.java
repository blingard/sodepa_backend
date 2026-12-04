package com.sodepa.erp.security;

import com.sodepa.erp.audit.infrastructure.repo.ClickHouseManager;
import com.sodepa.erp.audit.infrastructure.repo.DuckDbAuditManager;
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
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.AffectationPosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.DelegationPouvoirRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.DerogationPermissionRepository;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.share.*;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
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
                Set.of(), "admin@sodepa.cm", Set.of(Permissions.WORKFLOW_READ),
                "sid", "jwt", "iam", Set.of(), true
        );
        SecurityContextHolder.getContext().setAuthentication(
                new CurrentUserAuthenticationToken("admin_maker", "jwt", List.of(), adminWithoutPerm)
        );

        assertFalse(utilsService.isAdmin());
        assertThrows(AccesRefuseException.class, () -> utilsService.hasPermission(Permissions.VALIDATE_BUDGET));
        assertThrows(AccesRefuseException.class, () -> utilsService.hasAnyPermission(Permissions.VALIDATE_BUDGET, Permissions.SYSTEM_CONFIG));
        assertDoesNotThrow(() -> utilsService.hasPermission(Permissions.WORKFLOW_READ));

        PosteEntity posteDg = new PosteEntity();
        posteDg.setCodePoste("POSTE_DG");
        posteDg.setIntitule("Directeur Général");
        EmployeEntity empDg = new EmployeEntity();
        empDg.setPoste(posteDg);
        assertFalse(utilsService.isSuperviseurOuAdmin(empDg, adminWithoutPerm));

        UserData supervisor = new UserData(
                "superviseur", "Sup", UUID.randomUUID().toString(),
                Set.of(), "sup@sodepa.cm", Set.of(Permissions.WORKFLOW_SUPERVISION),
                "sid", "jwt", "iam", Set.of(), false
        );
        assertTrue(utilsService.isSuperviseurOuAdmin(null, supervisor));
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
                .permissions(new HashSet<>(Set.of(Permissions.WORKFLOW_READ)))
                .build();
        when(userRepo.findById(userId)).thenReturn(Optional.of(adminMaker));
        when(affPosteRepo.findByUtilisateurId(userId)).thenReturn(List.of());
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
        assertTrue(resolved.contains(Permissions.WORKFLOW_READ));
        assertTrue(resolved.contains(Permissions.SYSTEM_MONITORING));
        assertTrue(resolved.contains(Permissions.AUDIT_GLOBAL_READ));
    }

    @Test
    @DisplayName("AuditRestController exige une permission d'audit même pour admin_maker")
    void auditRestControllerShouldEnforcePermissionNotUsername() {
        UtilsService utilsService = new UtilsService();
        ClickHouseManager ch = mock(ClickHouseManager.class);
        when(ch.listActivities(10)).thenReturn(List.of());
        AuditRestController controller = new AuditRestController(mock(DuckDbAuditManager.class), ch, utilsService);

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
        assertTrue(seededRules.stream().anyMatch(r -> "SOD-TRE-001".equals(r.getCodeRegle())));
        assertThrows(IllegalStateException.class, () -> iam.verifierConformiteMatriceSod("UTILISATEUR:cumul", Set.of(),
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
                .permissions(Set.of(Permissions.WORKFLOW_READ))
                .build();
        when(enginePort.resolveAuthContext(validatorId))
                .thenReturn(new UserManagementEnginePort.AuthContext(validatorOutput, Set.of()));

        UtilsService realUtils = new UtilsService();
        doAnswer(inv -> {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            assertNotNull(auth);
            assertEquals("desire.wetjeng", auth.getName());
            assertTrue(auth.getAuthorities().stream().noneMatch(a -> a.getAuthority().startsWith("ROLE_")));
            assertEquals(Set.of("WORKFLOW_READ"),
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

        Set<String> codes = new HashSet<>();
        for (var item : all) {
            assertTrue(codes.add(item.code()), "Permission dupliquée dans le catalogue: " + item.code());
            assertFalse(item.domaine().isBlank(), "Domaine vide pour " + item.code());
            assertFalse(item.domaineLibelle().isBlank(), "Libellé de domaine vide pour " + item.code());
            assertFalse(item.libelle().isBlank(), "Libellé vide pour " + item.code());
            assertFalse(item.description().isBlank(), "Description vide pour " + item.code());
        }

        var systemOnly = controller.listerPermissions("SYSTEME").getBody();
        assertNotNull(systemOnly);
        assertEquals(Set.of("SYSTEM_CONFIG", "SYSTEM_MONITORING", "AUDIT_GLOBAL_READ"),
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
}
