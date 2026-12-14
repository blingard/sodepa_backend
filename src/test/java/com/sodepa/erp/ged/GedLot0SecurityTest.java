package com.sodepa.erp.ged;

import com.sodepa.erp.ged.adapters.sodepa.SodepaGedDirectoryAdapter;
import com.sodepa.erp.ged.adapters.sodepa.SodepaGedIdentityAdapter;
import com.sodepa.erp.ged.adapters.sodepa.SodepaGedNotificationAdapter;
import com.sodepa.erp.ged.core.config.GedCoreAutoConfiguration;
import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.courrier.GedCourrierFeatureConfiguration;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;
import com.sodepa.erp.ged.core.domain.GedAccessDeniedException;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.presentation.rest.GedCapabilitiesController;
import com.sodepa.erp.ged.core.spi.GedNotificationPort;
import com.sodepa.erp.notification.application.NotificationService;
import com.sodepa.erp.notification.infrastructure.entities.CanalNotification;
import com.sodepa.erp.notification.presentation.dto.DispatchNotificationRequest;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutUnite;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeUniteOrganisationnelle;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import com.sodepa.erp.share.CurrentUserAuthenticationToken;
import com.sodepa.erp.share.PosteData;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.utils.Permissions;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@DisplayName("Sécurité fail-closed, confidentialité et feature flags du socle GED (Lot 0)")
class GedLot0SecurityTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @AfterEach
    void cleanSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("GedIdentityPort est strictement fail-closed sans session et sans permission explicite")
    void identityAdapterIsStrictlyFailClosedEvenIfUserDataFlaggedAdmin() {
        PosteRepository posteRepository = mock(PosteRepository.class);
        UtilsService utilsService = new UtilsService();
        GedProperties properties = new GedProperties();
        SodepaGedIdentityAdapter adapter = new SodepaGedIdentityAdapter(utilsService, posteRepository, properties,
                org.mockito.Mockito.mock(com.sodepa.erp.rh.infrastructure.repo.EmployeRepository.class),
                org.mockito.Mockito.mock(com.sodepa.erp.organigramme.infrastructure.adapter.PostesOccupes.class));

        // 1. Aucune authentification dans SecurityContextHolder
        assertTrue(adapter.getCurrentActor().isEmpty());
        assertThrows(GedAccessDeniedException.class, adapter::requireCurrentActor);
        assertThrows(GedAccessDeniedException.class, () -> adapter.requirePermission("VIEW_DOCUMENT_GED"));
        assertFalse(adapter.hasPermission("VIEW_DOCUMENT_GED"));

        // 2. Jeton non conforme (pas un CurrentUserAuthenticationToken) -> refusé
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("intruder", "n/a", List.of()));
        assertTrue(adapter.getCurrentActor().isEmpty());
        assertThrows(GedAccessDeniedException.class, adapter::requireCurrentActor);

        // 3. Même avec flag isAdmin=true sur UserData, aucune permission GED n'est accordée sans habilitation explicite
        UserData privilegedFlagWithoutPermission = UserData.builder()
                .userId(UUID.randomUUID().toString())
                .username("chef.courrier")
                .name("Chef Courrier")
                .permissions(Set.of(Permissions.GET_ORGANIGRAMME_INFO))
                .posteData(Set.of())
                .isAdmin(true)
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new CurrentUserAuthenticationToken("chef.courrier", "jwt-fake", List.of(), privilegedFlagWithoutPermission));

        assertThrows(GedAccessDeniedException.class, () -> adapter.requirePermission("VIEW_DOCUMENT_GED"));
        assertFalse(adapter.hasPermission("VIEW_DOCUMENT_GED"));
        assertThrows(GedAccessDeniedException.class, () -> adapter.requirePermission("PERMISSION_INEXISTANTE"));
        assertFalse(adapter.hasPermission("PERMISSION_INEXISTANTE"));
        assertThrows(GedAccessDeniedException.class, () -> adapter.requirePermission("   "));

        // 4. Avec VIEW_DOCUMENT_GED explicite : résolution complète des postes et unités
        UniteOrganisationnelleEntity servCourrier = UniteOrganisationnelleEntity.builder()
                .id(UUID.randomUUID())
                .code("SERV_COURRIER")
                .intitule("Service du Courrier & Liaison")
                .typeUnite(TypeUniteOrganisationnelle.SERVICE)
                .materializedPath("/CA/DG/SERV_COURRIER/")
                .statut(StatutUnite.ACTIF)
                .build();
        PosteEntity posteCourrier = PosteEntity.builder()
                .id(UUID.randomUUID())
                .codePoste("POSTE_CHEF_COURRIER")
                .intitule("Chef Service du Courrier")
                .uniteOrganisationnelle(servCourrier)
                .build();
        when(posteRepository.findByCodePoste("POSTE_CHEF_COURRIER")).thenReturn(Optional.of(posteCourrier));

        UserData authorizedUser = UserData.builder()
                .userId(UUID.randomUUID().toString())
                .username("flora.fuben")
                .name("Flora Fuben")
                .permissions(Set.of(Permissions.VIEW_DOCUMENT_GED))
                .posteData(Set.of(new PosteData(posteCourrier.getId().toString(), "Chef", "POSTE_CHEF_COURRIER", Set.of())))
                .isAdmin(false)
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new CurrentUserAuthenticationToken("flora.fuben", "jwt-ok", List.of(), authorizedUser));

        adapter.requirePermission("VIEW_DOCUMENT_GED");
        assertTrue(adapter.hasPermission("VIEW_DOCUMENT_GED"));
        var actor = adapter.requireCurrentActor();
        assertThat(actor.username()).isEqualTo("flora.fuben");
        assertThat(actor.posteCodes()).containsExactly("POSTE_CHEF_COURRIER");
        assertThat(actor.unitCodes()).containsExactly("SERV_COURRIER");
    }

    @Test
    @DisplayName("GedProperties applique des défauts fail-closed et rejette les configurations incohérentes")
    void gedPropertiesEnforcesSafeDefaultsAndValidation() {
        GedProperties defaults = new GedProperties();
        assertThat(defaults.getPublicPortal().isEnabled()).isFalse();
        assertThat(defaults.getEditor().isExclusiveLock()).isTrue();
        assertThat(defaults.getEditor().isWatermarkOnView()).isTrue();
        assertThat(defaults.getStorage().getMaxFileSizeMb()).isEqualTo(20);
        assertThat(defaults.getCourrier().isEnabled()).isTrue();
        assertThat(defaults.getAnalytics().getProvider()).isEqualTo(GedProperties.AnalyticsProvider.CLICKHOUSE);
        assertThat(validator.validate(defaults)).isEmpty();

        GedProperties invalid = new GedProperties();
        invalid.getStorage().setBucketArchives(invalid.getStorage().getBucketTravail());
        invalid.getCourrier().setRelanceAvantEcheanceJours(10);
        invalid.getCourrier().setSlaDefautJours(5);
        invalid.getStorage().setMaxFileSizeMb(500);

        Set<ConstraintViolation<GedProperties>> violations = validator.validate(invalid);
        assertThat(violations).hasSizeGreaterThanOrEqualTo(3);
    }

    @Test
    @DisplayName("La matrice de confidentialité et de cycle de vie encadre strictement PUBLIC_EXTERNE et les filigranes")
    void confidentialityAndLifecycleEnforcePublicExterneGuards() {
        assertThat(ConfidentialityLevel.values()).hasSize(5);
        assertTrue(ConfidentialityLevel.PUBLIC_EXTERNE.isExternallyPublishable());
        assertFalse(ConfidentialityLevel.PUBLIC_INTERNE.isExternallyPublishable());
        assertFalse(ConfidentialityLevel.RESTREINT_UNITE.isExternallyPublishable());
        assertFalse(ConfidentialityLevel.CONFIDENTIEL.isExternallyPublishable());
        assertFalse(ConfidentialityLevel.TRES_CONFIDENTIEL.isExternallyPublishable());

        assertTrue(ConfidentialityLevel.CONFIDENTIEL.requiresDynamicWatermark());
        assertTrue(ConfidentialityLevel.TRES_CONFIDENTIEL.requiresDynamicWatermark());
        assertFalse(ConfidentialityLevel.PUBLIC_EXTERNE.requiresDynamicWatermark());
        assertTrue(ConfidentialityLevel.TRES_CONFIDENTIEL.requiresReadAudit());

        assertTrue(DocumentLifecycleStatus.VALIDE_PUBLIE.allowsExternalExposure());
        assertTrue(DocumentLifecycleStatus.ARCHIVE_PROBANT.allowsExternalExposure());
        assertFalse(DocumentLifecycleStatus.BROUILLON.allowsExternalExposure());
        assertFalse(DocumentLifecycleStatus.EN_VALIDATION.allowsExternalExposure());
        assertFalse(DocumentLifecycleStatus.A_SIGNER.allowsExternalExposure());
        assertFalse(DocumentLifecycleStatus.OBSOLETE.allowsExternalExposure());
        assertFalse(DocumentLifecycleStatus.DETRUIT.allowsExternalExposure());
    }

    @Test
    @DisplayName("GedCapabilitiesController exige VIEW_DOCUMENT_GED et ne retourne que les flags fonctionnels")
    void capabilitiesControllerRequiresPermission() {
        PosteRepository posteRepository = mock(PosteRepository.class);
        GedProperties properties = new GedProperties();
        SodepaGedIdentityAdapter identityAdapter = new SodepaGedIdentityAdapter(new UtilsService(), posteRepository, properties,
                org.mockito.Mockito.mock(com.sodepa.erp.rh.infrastructure.repo.EmployeRepository.class),
                org.mockito.Mockito.mock(com.sodepa.erp.organigramme.infrastructure.adapter.PostesOccupes.class));
        GedCapabilitiesController controller = new GedCapabilitiesController(properties, identityAdapter);

        assertThrows(GedAccessDeniedException.class, controller::getCapabilities);

        UserData authorized = UserData.builder()
                .userId(UUID.randomUUID().toString())
                .username("agent.ged")
                .name("Agent GED")
                .permissions(Set.of(Permissions.VIEW_DOCUMENT_GED))
                .posteData(Set.of())
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new CurrentUserAuthenticationToken("agent.ged", "jwt", List.of(), authorized));

        var response = controller.getCapabilities();
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().publicPortalEnabled()).isFalse();
        assertThat(response.getBody().publicVerifyEnabled()).isFalse();
        assertThat(response.getBody().exclusiveLock()).isTrue();
        assertThat(response.getBody().confidentialityLevels()).containsExactly(
                "PUBLIC_EXTERNE", "PUBLIC_INTERNE", "RESTREINT_UNITE", "CONFIDENTIEL", "TRES_CONFIDENTIEL");
    }

    @Test
    @DisplayName("Le feature flag ged.courrier.enabled active ou désactive proprement le module GEC")
    void courrierFeatureFlagTogglesModule() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withUserConfiguration(GedCoreAutoConfiguration.class, GedCourrierFeatureConfiguration.class);

        runner.withPropertyValues("ged.courrier.enabled=true")
                .run(ctx -> assertThat(ctx).hasSingleBean(GedCourrierFeatureConfiguration.GedCourrierModuleStatus.class));

        runner.withPropertyValues("ged.courrier.enabled=false")
                .run(ctx -> assertThat(ctx).doesNotHaveBean(GedCourrierFeatureConfiguration.GedCourrierModuleStatus.class));
    }

    @Test
    @DisplayName("SodepaGedDirectoryAdapter résout les ancêtres hiérarchiques de SERV_COURRIER et SodepaGedNotificationAdapter valide ses entrées")
    void directoryAndNotificationAdaptersBehaveSafely() {
        UniteOrganisationnelleRepository uniteRepo = mock(UniteOrganisationnelleRepository.class);
        PosteRepository posteRepo = mock(PosteRepository.class);
        SodepaGedDirectoryAdapter dirAdapter = new SodepaGedDirectoryAdapter(uniteRepo, posteRepo);

        UniteOrganisationnelleEntity servCourrier = UniteOrganisationnelleEntity.builder()
                .id(UUID.randomUUID())
                .code("SERV_COURRIER")
                .intitule("Service du Courrier & Liaison")
                .typeUnite(TypeUniteOrganisationnelle.SERVICE)
                .materializedPath("/CA/DG/SERV_COURRIER/")
                .statut(StatutUnite.ACTIF)
                .build();
        when(uniteRepo.findByCode("SERV_COURRIER")).thenReturn(Optional.of(servCourrier));

        assertThat(dirAdapter.findAncestorUnitCodes("SERV_COURRIER")).containsExactly("CA", "DG");
        assertThat(dirAdapter.findAncestorUnitCodes("   ")).isEmpty();

        NotificationService notificationService = mock(NotificationService.class);
        SodepaGedNotificationAdapter notifAdapter = new SodepaGedNotificationAdapter(notificationService);

        assertThrows(GedValidationException.class, () -> notifAdapter.notify(
                new GedNotificationPort.GedNotificationCommand(
                        "pas-un-uuid", "Dest", "a@sodepa.cm", null, "Sujet", "Corps",
                        "GED_TEST", "DOCUMENT_GED", "1", Set.of("IN_APP"), Map.of(), "idem-1")));
        assertThrows(GedValidationException.class, () -> notifAdapter.notify(
                new GedNotificationPort.GedNotificationCommand(
                        UUID.randomUUID().toString(), "Dest", "a@sodepa.cm", null, "Sujet", "Corps",
                        "GED_TEST", "DOCUMENT_GED", "1", Set.of("CANAL_INCONNU"), Map.of(), "idem-2")));
        verifyNoInteractions(notificationService);

        UUID userId = UUID.randomUUID();
        notifAdapter.notify(new GedNotificationPort.GedNotificationCommand(
                userId.toString(), "DG", "dg@sodepa.cm", null,
                "Nouveau courrier à imputer", "Courrier CA-2026-0001 reçu.",
                "GEC_NOUVEAU_COURRIER", "GEC_COURRIER", "doc-1",
                Set.of("IN_APP", "EMAIL"), Map.of("chrono", "CA-2026-0001"), "idem-3"));
        verify(notificationService).dispatchMultiChannel(any(DispatchNotificationRequest.class));
    }
}
