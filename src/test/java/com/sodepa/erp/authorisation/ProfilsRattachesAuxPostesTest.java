package com.sodepa.erp.authorisation;

import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.authentication.application.ports.KeycloakProvisioningPort;
import com.sodepa.erp.authorisation.application.IamGouvernanceService;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilPosteEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.RegleSodEntity;
import com.sodepa.erp.authorisation.infrastructure.repo.AffectationProfilUtilisateurRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilFonctionnelRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilPosteRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.RegleSodRepository;
import com.sodepa.erp.authorisation.infrastructure.seeder.Ref05Ref06Ref07Seeder;
import com.sodepa.erp.authorisation.presentation.responses.ProfilPosteResponse;
import com.sodepa.erp.organigramme.infrastructure.entities.AffectationPosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.DelegationPouvoirEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutAffectation;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutDelegation;
import com.sodepa.erp.organigramme.infrastructure.repo.AffectationPosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.DelegationPouvoirRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.DerogationPermissionRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.share.FileStorageService;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.user.infrastructure.adapter.UserSeeder;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.utils.UserManagementEngine;
import com.sodepa.erp.utils.UserManagementEnginePort;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Lot 1 du plan de contrôle d'accès : « la base décide ».
 * <p>
 * Les profils se rattachent aux postes, plus à des comptes nommés ; tout
 * rattachement passe par la matrice de séparation des tâches ; le seeder ne
 * reprend plus la main sur les profils existants ; les comptes racines
 * désactivés le restent.
 * </p>
 */
class ProfilsRattachesAuxPostesTest {

    private static final UUID POSTE_DAF_ID = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000001");
    private static final UUID TITULAIRE_ID = UUID.fromString("bbbbbbbb-0000-0000-0000-000000000001");

    private final ProfilFonctionnelRepository profilRepo = mock(ProfilFonctionnelRepository.class);
    private final AffectationProfilUtilisateurRepository affProfilRepo = mock(AffectationProfilUtilisateurRepository.class);
    private final RegleSodRepository regleRepo = mock(RegleSodRepository.class);
    private final UserRepository userRepo = mock(UserRepository.class);
    private final ProfilPosteRepository profilPosteRepo = mock(ProfilPosteRepository.class);
    private final PosteRepository posteRepo = mock(PosteRepository.class);
    private final AffectationPosteRepository affPosteRepo = mock(AffectationPosteRepository.class);
    private final UserManagementEnginePort enginePort = mock(UserManagementEnginePort.class);
    private final UtilsService utilsService = mock(UtilsService.class);

    private IamGouvernanceService iam;
    private PosteEntity posteDaf;
    private UtilisateurEntity titulaire;

    @BeforeEach
    void preparer() {
        iam = new IamGouvernanceService(profilRepo, affProfilRepo, regleRepo, userRepo, null, null,
                profilPosteRepo, posteRepo, affPosteRepo);
        ReflectionTestUtils.setField(iam, "userManagementEnginePort", enginePort);
        ReflectionTestUtils.setField(iam, "utilsService", utilsService);

        posteDaf = PosteEntity.builder().id(POSTE_DAF_ID).codePoste("POSTE_DIRECTEUR_DAF").intitule("Directeur DAF")
                .permissions(new HashSet<>(Set.of(Permissions.GET_FULL_BANK_INFO))).build();
        titulaire = UtilisateurEntity.builder().id(TITULAIRE_ID).username("desire.wetjeng").actif(true)
                .natureCompte(NatureCompte.EMPLOYE).build();

        when(posteRepo.findById(POSTE_DAF_ID)).thenReturn(Optional.of(posteDaf));
        when(profilPosteRepo.findByPosteId(POSTE_DAF_ID)).thenReturn(List.of());
        when(profilPosteRepo.findByPosteIdAndProfilCodeIgnoreCase(any(), anyString())).thenReturn(Optional.empty());
        when(profilPosteRepo.save(any())).thenAnswer(inv -> {
            ProfilPosteEntity r = inv.getArgument(0);
            r.setId(UUID.randomUUID());
            return r;
        });
        when(regleRepo.findByActifTrueOrderByCodeRegleAsc()).thenReturn(List.of(
                regle("SOD-TRE-001", "PERMISSION_VS_PERMISSION",
                        Permissions.SIGNER_DAF_APPROVISIONNEMENT.name(), Permissions.SIGNER_DG_APPROVISIONNEMENT.name()),
                regle("SOD-REF-005", "PROFIL_VS_PROFIL", "PROFIL_ADMIN_TECHNIQUE_CI", "PROFIL_DAF_VALIDATION")));
    }

    @AfterEach
    void nettoyer() {
        SecurityContextHolder.clearContext();
    }

    private static RegleSodEntity regle(String code, String type, String a, String b) {
        return RegleSodEntity.builder().codeRegle(code).typeIncompatibilite(type).elementA(a).elementB(b)
                .regleGestionRef("RG").risqueMetier("risque").bloquant(true).actif(true).build();
    }

    private static ProfilFonctionnelEntity profil(String code, Permissions... permissions) {
        return ProfilFonctionnelEntity.builder().id(UUID.randomUUID()).code(code).libelle(code)
                .permissions(new HashSet<>(Set.of(permissions))).actif(true).build();
    }

    private void profilConnu(ProfilFonctionnelEntity profil) {
        when(profilRepo.findByCodeIgnoreCase(profil.getCode())).thenReturn(Optional.of(profil));
    }

    private void titulaireActif() {
        when(affPosteRepo.findByPosteIdAndStatut(POSTE_DAF_ID, StatutAffectation.ACTIF)).thenReturn(List.of(
                AffectationPosteEntity.builder().employe(EmployeEntity.builder().id(UUID.randomUUID()).utilisateur(titulaire).build()).poste(posteDaf)
                        .dateDebut(LocalDate.now().minusYears(1)).statut(StatutAffectation.ACTIF).build()));
    }

    @Nested
    @DisplayName("Rattacher un profil à un poste")
    class Rattacher {

        @Test
        @DisplayName("enregistre le rattachement et invalide le cache des droits")
        void rattache() {
            ProfilFonctionnelEntity daf = profil("PROFIL_DAF_VALIDATION", Permissions.SIGNER_DAF_APPROVISIONNEMENT);
            profilConnu(daf);
            titulaireActif();
            when(enginePort.resolveEffectivePermissions(TITULAIRE_ID)).thenReturn(Set.of(Permissions.GET_FULL_BANK_INFO));

            ProfilPosteResponse reponse = iam.rattacherProfilAuPoste(POSTE_DAF_ID, "PROFIL_DAF_VALIDATION");

            assertEquals(POSTE_DAF_ID, reponse.posteId());
            assertEquals("PROFIL_DAF_VALIDATION", reponse.codeProfil());
            assertTrue(reponse.permissions().contains(Permissions.SIGNER_DAF_APPROVISIONNEMENT));
            verify(profilPosteRepo).save(any());
            verify(enginePort).evictAuthCache(null);
        }

        @Test
        @DisplayName("refuse un profil qui crée un cumul interdit chez un titulaire")
        void refuseUnCumulChezLeTitulaire() {
            ProfilFonctionnelEntity dg = profil("PROFIL_DG", Permissions.SIGNER_DG_APPROVISIONNEMENT);
            profilConnu(dg);
            titulaireActif();
            // Le titulaire détient déjà le visa DAF, par exemple par une attribution nominative.
            when(enginePort.resolveEffectivePermissions(TITULAIRE_ID)).thenReturn(Set.of(Permissions.SIGNER_DAF_APPROVISIONNEMENT));

            IllegalStateException e = assertThrows(IllegalStateException.class,
                    () -> iam.rattacherProfilAuPoste(POSTE_DAF_ID, "PROFIL_DG"));

            assertTrue(e.getMessage().contains("SOD-TRE-001"));
            assertTrue(e.getMessage().contains("desire.wetjeng"));
            verify(profilPosteRepo, never()).save(any());
        }

        @Test
        @DisplayName("refuse un profil incompatible avec un profil déjà rattaché au poste")
        void refuseUnCumulDeProfilsSurLePoste() {
            ProfilFonctionnelEntity admin = profil("PROFIL_ADMIN_TECHNIQUE_CI", Permissions.SYSTEM_CONFIG);
            profilConnu(admin);
            ProfilFonctionnelEntity daf = profil("PROFIL_DAF_VALIDATION", Permissions.VALIDATE_OR_REJECT_COMPTE);
            when(profilPosteRepo.findByPosteId(POSTE_DAF_ID)).thenReturn(List.of(
                    ProfilPosteEntity.builder().posteId(POSTE_DAF_ID).profil(daf).build()));

            IllegalStateException e = assertThrows(IllegalStateException.class,
                    () -> iam.rattacherProfilAuPoste(POSTE_DAF_ID, "PROFIL_ADMIN_TECHNIQUE_CI"));

            assertTrue(e.getMessage().contains("SOD-REF-005"));
            assertTrue(e.getMessage().contains("POSTE:POSTE_DIRECTEUR_DAF"));
            verify(profilPosteRepo, never()).save(any());
        }

        @Test
        @DisplayName("accepte un profil quand le conflit existait déjà sans lui (poste semé avec toutes les permissions)")
        void accepteUnConflitPreexistant() {
            posteDaf.setPermissions(new HashSet<>(Set.of(Permissions.values())));
            ProfilFonctionnelEntity dg = profil("PROFIL_DG", Permissions.SIGNER_DG_APPROVISIONNEMENT);
            profilConnu(dg);

            assertDoesNotThrow(() -> iam.rattacherProfilAuPoste(POSTE_DAF_ID, "PROFIL_DG"));
            verify(profilPosteRepo).save(any());
        }

        @Test
        @DisplayName("refuse en 409 un profil déjà rattaché")
        void refuseUnDoublon() {
            ProfilFonctionnelEntity daf = profil("PROFIL_DAF_VALIDATION");
            profilConnu(daf);
            when(profilPosteRepo.findByPosteIdAndProfilCodeIgnoreCase(POSTE_DAF_ID, "PROFIL_DAF_VALIDATION"))
                    .thenReturn(Optional.of(ProfilPosteEntity.builder().posteId(POSTE_DAF_ID).profil(daf).build()));

            ConflitMetierException e = assertThrows(ConflitMetierException.class,
                    () -> iam.rattacherProfilAuPoste(POSTE_DAF_ID, "PROFIL_DAF_VALIDATION"));
            assertEquals("PROFIL_DEJA_RATTACHE", e.getCode());
        }

        @Test
        @DisplayName("refuse en 409 un profil désactivé")
        void refuseUnProfilInactif() {
            ProfilFonctionnelEntity daf = profil("PROFIL_DAF_VALIDATION");
            daf.setActif(false);
            profilConnu(daf);

            ConflitMetierException e = assertThrows(ConflitMetierException.class,
                    () -> iam.rattacherProfilAuPoste(POSTE_DAF_ID, "PROFIL_DAF_VALIDATION"));
            assertEquals("PROFIL_INACTIF", e.getCode());
        }

        @Test
        @DisplayName("refuse que le titulaire rattache un profil à son propre poste")
        void refuseLAutoAttribution() {
            profilConnu(profil("PROFIL_DAF_VALIDATION"));
            titulaireActif();
            when(utilsService.getCurrentUserIdOrNull()).thenReturn(TITULAIRE_ID);

            ConflitMetierException e = assertThrows(ConflitMetierException.class,
                    () -> iam.rattacherProfilAuPoste(POSTE_DAF_ID, "PROFIL_DAF_VALIDATION"));
            assertEquals("AUTO_ATTRIBUTION_INTERDITE", e.getCode());
            verify(profilPosteRepo, never()).save(any());
        }

        @Test
        @DisplayName("répond 404 sur un poste ou un profil inconnu")
        void ressourcesInconnues() {
            UUID inconnu = UUID.randomUUID();
            when(posteRepo.findById(inconnu)).thenReturn(Optional.empty());
            when(profilRepo.findByCodeIgnoreCase("PROFIL_FANTOME")).thenReturn(Optional.empty());

            assertThrows(RessourceIntrouvableException.class, () -> iam.rattacherProfilAuPoste(inconnu, "PROFIL_DG"));
            assertThrows(RessourceIntrouvableException.class, () -> iam.rattacherProfilAuPoste(POSTE_DAF_ID, "PROFIL_FANTOME"));
        }

        @Test
        @DisplayName("exige INIT_UPDATE_USER d'un appelant authentifié, comme la route")
        void exigeLaPermissionDeLaRoute() {
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken("ayissi.mba", "jwt", List.of()));
            doThrow(new AccesRefuseException("refus")).when(utilsService).hasPermission(Permissions.INIT_UPDATE_USER);

            assertThrows(AccesRefuseException.class, () -> iam.rattacherProfilAuPoste(POSTE_DAF_ID, "PROFIL_DG"));
            assertThrows(AccesRefuseException.class, () -> iam.detacherProfilDuPoste(POSTE_DAF_ID, "PROFIL_DG"));
            verify(profilPosteRepo, never()).save(any());
            verify(profilPosteRepo, never()).delete(any());
        }
    }

    @Nested
    @DisplayName("Détacher un profil d'un poste")
    class Detacher {

        @Test
        @DisplayName("supprime le rattachement et invalide le cache des droits")
        void detache() {
            ProfilPosteEntity rattachement = ProfilPosteEntity.builder().posteId(POSTE_DAF_ID)
                    .profil(profil("PROFIL_DAF_VALIDATION")).build();
            when(profilPosteRepo.findByPosteIdAndProfilCodeIgnoreCase(POSTE_DAF_ID, "PROFIL_DAF_VALIDATION"))
                    .thenReturn(Optional.of(rattachement));

            iam.detacherProfilDuPoste(POSTE_DAF_ID, "PROFIL_DAF_VALIDATION");

            verify(profilPosteRepo).delete(rattachement);
            verify(enginePort).evictAuthCache(null);
        }

        @Test
        @DisplayName("répond 404 si le profil n'est pas rattaché")
        void absent() {
            assertThrows(RessourceIntrouvableException.class,
                    () -> iam.detacherProfilDuPoste(POSTE_DAF_ID, "PROFIL_DAF_VALIDATION"));
            verify(profilPosteRepo, never()).delete(any());
        }
    }

    @Nested
    @DisplayName("Résolution des droits")
    class Resolution {

        private final DelegationPouvoirRepository delRepo = mock(DelegationPouvoirRepository.class);
        private UserManagementEngine engine;

        @BeforeEach
        void preparerMoteur() {
            engine = new UserManagementEngine(userRepo, mock(FileStorageService.class), affPosteRepo, delRepo,
                    mock(DerogationPermissionRepository.class));
            ReflectionTestUtils.setField(engine, "affectationProfilRepository", affProfilRepo);
            ReflectionTestUtils.setField(engine, "profilPosteRepository", profilPosteRepo);
            when(userRepo.findById(TITULAIRE_ID)).thenReturn(Optional.of(titulaire));
            when(delRepo.findByDelegataireIdAndStatut(any(), any())).thenReturn(List.of());
        }

        @Test
        @DisplayName("le titulaire d'un poste reçoit les permissions des profils actifs du poste, pas des profils désactivés")
        void titulaire() {
            ProfilFonctionnelEntity inactif = profil("PROFIL_ANCIEN", Permissions.SYSTEM_CONFIG);
            inactif.setActif(false);
            when(affPosteRepo.findByEmployeUtilisateurIdAndStatut(TITULAIRE_ID, StatutAffectation.ACTIF)).thenReturn(List.of(
                    AffectationPosteEntity.builder().employe(EmployeEntity.builder().id(UUID.randomUUID()).utilisateur(titulaire).build()).poste(posteDaf)
                            .dateDebut(LocalDate.now().minusYears(1)).statut(StatutAffectation.ACTIF).build()));
            when(profilPosteRepo.findByPosteIdIn(Set.of(POSTE_DAF_ID))).thenReturn(List.of(
                    ProfilPosteEntity.builder().posteId(POSTE_DAF_ID)
                            .profil(profil("PROFIL_DAF_VALIDATION", Permissions.SIGNER_DAF_APPROVISIONNEMENT)).build(),
                    ProfilPosteEntity.builder().posteId(POSTE_DAF_ID).profil(inactif).build()));

            Set<Permissions> droits = engine.resolveEffectivePermissions(TITULAIRE_ID);

            assertTrue(droits.contains(Permissions.GET_FULL_BANK_INFO), "permission propre au poste");
            assertTrue(droits.contains(Permissions.SIGNER_DAF_APPROVISIONNEMENT), "permission du profil rattaché");
            assertFalse(droits.contains(Permissions.SYSTEM_CONFIG), "profil désactivé");
        }

        @Test
        @DisplayName("le délégataire reçoit aussi les profils du poste du délégant")
        void delegataire() {
            UUID delegataireId = UUID.randomUUID();
            UtilisateurEntity delegataire = UtilisateurEntity.builder().id(delegataireId).username("interim").actif(true)
                    .natureCompte(NatureCompte.EMPLOYE).build();
            when(userRepo.findById(delegataireId)).thenReturn(Optional.of(delegataire));
            when(delRepo.findByDelegataireIdAndStatut(delegataireId, StatutDelegation.ACTIVE)).thenReturn(List.of(
                    DelegationPouvoirEntity.builder().delegant(titulaire).delegataire(delegataire)
                            .dateDebut(Instant.now().minus(1, ChronoUnit.DAYS)).statut(StatutDelegation.ACTIVE).build()));
            when(affPosteRepo.findByEmployeUtilisateurIdAndStatut(TITULAIRE_ID, StatutAffectation.ACTIF)).thenReturn(List.of(
                    AffectationPosteEntity.builder().employe(EmployeEntity.builder().id(UUID.randomUUID()).utilisateur(titulaire).build()).poste(posteDaf)
                            .dateDebut(LocalDate.now().minusYears(1)).statut(StatutAffectation.ACTIF).build()));
            when(profilPosteRepo.findByPosteIdIn(anyCollection())).thenReturn(List.of(
                    ProfilPosteEntity.builder().posteId(POSTE_DAF_ID)
                            .profil(profil("PROFIL_DAF_VALIDATION", Permissions.SIGNER_DAF_APPROVISIONNEMENT)).build()));

            assertTrue(engine.resolveEffectivePermissions(delegataireId).contains(Permissions.SIGNER_DAF_APPROVISIONNEMENT));
        }
    }

    @Nested
    @DisplayName("Seeder des profils")
    class SeederDesProfils {

        private final List<ProfilFonctionnelEntity> crees = new ArrayList<>();
        private final IamGouvernanceService iamMock = mock(IamGouvernanceService.class);

        @BeforeEach
        void preparerSeeder() {
            when(regleRepo.count()).thenReturn(1L);
            when(regleRepo.findByCodeRegleIgnoreCase(any())).thenReturn(Optional.of(new RegleSodEntity()));
            when(profilRepo.save(any())).thenAnswer(inv -> {
                ProfilFonctionnelEntity p = inv.getArgument(0);
                crees.add(p);
                return p;
            });
        }

        @Test
        @DisplayName("ne rajoute aucune permission à un profil existant")
        void nEnrichitPasUnProfilExistant() {
            ProfilFonctionnelEntity dgReduit = profil("PROFIL_DG", Permissions.VIEW_DOCUMENT_GED);
            when(profilRepo.findByCodeIgnoreCase(any())).thenReturn(Optional.empty());
            when(profilRepo.findByCodeIgnoreCase("PROFIL_DG")).thenReturn(Optional.of(dgReduit));
            when(posteRepo.findByCodePoste(any())).thenReturn(Optional.empty());

            new Ref05Ref06Ref07Seeder(profilRepo, regleRepo, posteRepo, iamMock).run();

            assertEquals(Set.of(Permissions.VIEW_DOCUMENT_GED), dgReduit.getPermissions());
            assertTrue(crees.stream().noneMatch(p -> "PROFIL_DG".equals(p.getCode())));
            assertTrue(crees.stream().anyMatch(p -> "PROFIL_DAF_VALIDATION".equals(p.getCode())));
        }

        @Test
        @DisplayName("rattache aux postes de direction les seuls profils qu'il vient de créer, et à aucun compte nommé")
        void rattacheLesProfilsCreesAuxPostes() {
            PosteEntity posteDg = PosteEntity.builder().id(UUID.randomUUID()).codePoste("POSTE_DG").build();
            when(profilRepo.findByCodeIgnoreCase(any())).thenReturn(Optional.empty());
            // PROFIL_DRH existe déjà : l'administrateur a pu le détacher, le seeder ne le rattache pas de nouveau.
            when(profilRepo.findByCodeIgnoreCase("PROFIL_DRH")).thenReturn(Optional.of(profil("PROFIL_DRH")));
            when(posteRepo.findByCodePoste(any())).thenReturn(Optional.empty());
            when(posteRepo.findByCodePoste("POSTE_DG")).thenReturn(Optional.of(posteDg));
            when(posteRepo.findByCodePoste("POSTE_DIRECTEUR_DAF")).thenReturn(Optional.of(posteDaf));
            when(posteRepo.findByCodePoste("POSTE_SD_RH")).thenReturn(Optional.of(
                    PosteEntity.builder().id(UUID.randomUUID()).codePoste("POSTE_SD_RH").build()));

            new Ref05Ref06Ref07Seeder(profilRepo, regleRepo, posteRepo, iamMock).run();

            verify(iamMock).rattacherProfilAuPoste(posteDg.getId(), "PROFIL_DG");
            verify(iamMock).rattacherProfilAuPoste(POSTE_DAF_ID, "PROFIL_DAF_VALIDATION");
            verify(iamMock, never()).rattacherProfilAuPoste(any(), eq("PROFIL_DRH"));
            verify(iamMock, never()).affecterProfilAUtilisateur(any(), any(), any(), any(), any(), any());
            verifyNoInteractions(affProfilRepo, userRepo);
        }

        @Test
        @DisplayName("un rattachement refusé par l'IAM n'interrompt pas le démarrage")
        void unRefusNeBloquePas() {
            when(profilRepo.findByCodeIgnoreCase(any())).thenReturn(Optional.empty());
            when(posteRepo.findByCodePoste(any())).thenReturn(Optional.empty());
            when(posteRepo.findByCodePoste("POSTE_DIRECTEUR_DAF")).thenReturn(Optional.of(posteDaf));
            PosteEntity posteSdRh = PosteEntity.builder().id(UUID.randomUUID()).codePoste("POSTE_SD_RH").build();
            when(posteRepo.findByCodePoste("POSTE_SD_RH")).thenReturn(Optional.of(posteSdRh));
            when(iamMock.rattacherProfilAuPoste(any(), any())).thenThrow(new IllegalStateException("Conflit SoD"));

            assertDoesNotThrow(() -> new Ref05Ref06Ref07Seeder(profilRepo, regleRepo, posteRepo, iamMock).run());
            // Le refus opposé au DAF n'empêche pas le rattachement suivant.
            verify(iamMock).rattacherProfilAuPoste(POSTE_DAF_ID, "PROFIL_DAF_VALIDATION");
            verify(iamMock).rattacherProfilAuPoste(posteSdRh.getId(), "PROFIL_DRH");
        }
    }

    @Nested
    @DisplayName("Comptes racines")
    class ComptesRacines {

        private final KeycloakProvisioningPort keycloak = mock(KeycloakProvisioningPort.class);
        private final com.sodepa.erp.user.infrastructure.adapter.ComptesRacines comptesRacines =
                mock(com.sodepa.erp.user.infrastructure.adapter.ComptesRacines.class);
        private UtilisateurEntity maker;
        private UtilisateurEntity checker;

        @BeforeEach
        void preparerComptes() {
            maker = UtilisateurEntity.builder().id(UUID.fromString("00000000-0000-0000-0000-000000000001"))
                    .username("admin_maker").actif(false).natureCompte(NatureCompte.HORS_EMPLOYE).build();
            checker = UtilisateurEntity.builder().id(UUID.fromString("00000000-0000-0000-0000-000000000002"))
                    .username("admin_checker").actif(true).natureCompte(NatureCompte.HORS_EMPLOYE).build();
            when(userRepo.findById(maker.getId())).thenReturn(Optional.of(maker));
            when(userRepo.findById(checker.getId())).thenReturn(Optional.of(checker));
        }

        private UserSeeder seeder(boolean garderRacines, String... profils) {
            MockEnvironment env = new MockEnvironment();
            env.setActiveProfiles(profils);
            UserSeeder seeder = new UserSeeder(userRepo, keycloak, null, null, env, comptesRacines);
            ReflectionTestUtils.setField(seeder, "keepBootstrapRoots", garderRacines);
            return seeder;
        }

        @Test
        @DisplayName("un compte racine désactivé le reste ; chacun reçoit le profil « Administration initiale », complété")
        void neReactivePas() throws Exception {
            seeder(false).run();

            assertFalse(maker.isActif());
            verify(keycloak, never()).setUserActive(anyString(), eq(true));
            assertTrue(checker.isActif());
            verify(comptesRacines).preparer(maker);
            verify(comptesRacines).preparer(checker);
        }

        @Test
        @DisplayName("keep-bootstrap-roots réactive les comptes hors production seulement")
        void reactivationExplicite() throws Exception {
            seeder(true, "prod").run();
            assertFalse(maker.isActif());

            seeder(true, "dev").run();
            assertTrue(maker.isActif());
            verify(keycloak).setUserActive("admin_maker", true);
        }
    }
}
