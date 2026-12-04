package com.sodepa.erp.formation;

import com.sodepa.erp.formation.application.FormationService;
import com.sodepa.erp.formation.infrastructure.entities.FormationPlanEntity;
import com.sodepa.erp.formation.infrastructure.entities.StatutPlanFormation;
import com.sodepa.erp.formation.infrastructure.repo.FormationPlanRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Chaque visa du plan de formation exige sa propre permission (lot 3). Le
 * visa DAF s'ouvrait avec VALIDATE_BUDGET_PLAN, une permission de l'ancien
 * budget, et les trois visas avec VALIDATE_EMPLOYE : qui validait une fiche
 * d'employé pouvait viser au titre du SDRH, du DAF et du DG.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FormationVisasPermissionsTest {

    @Mock private FormationPlanRepository plans;
    @Mock private UtilsService utilsService;

    @InjectMocks private FormationService service;

    private FormationPlanEntity plan;

    @BeforeEach
    void preparer() {
        ReflectionTestUtils.setField(service, "utilsService", utilsService);
        // Le contrôle ne s'applique qu'à une requête authentifiée.
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("desire.wetjeng", "x"));
        plan = FormationPlanEntity.builder().id(UUID.randomUUID()).anneeExercice(2027).intitule("Plan 2027")
                .statut(StatutPlanFormation.BROUILLON).build();
        when(plans.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(plans.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(utilsService.getCurrentUserIdOrNull()).thenAnswer(inv -> UUID.randomUUID());
    }

    @AfterEach
    void nettoyer() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("sans VISER_PLAN_FORMATION_SDRH, pas de visa SDRH")
    void visaSdrhRefuse() {
        doThrow(new AccesRefuseException("refus")).when(utilsService).hasAnyPermission(Permissions.VISER_PLAN_FORMATION_SDRH);
        assertThrows(AccesRefuseException.class, () -> service.viserSdrh(plan.getId()));
        assertFalse(plan.isVisaSdrh());
        verify(plans, never()).save(any());
    }

    @Test
    @DisplayName("sans VISER_PLAN_FORMATION_DAF, pas de visa DAF")
    void visaDafRefuse() {
        plan.setVisaSdrh(true);
        plan.setVisaSdrhPar(UUID.randomUUID());
        doThrow(new AccesRefuseException("refus")).when(utilsService).hasAnyPermission(Permissions.VISER_PLAN_FORMATION_DAF);
        assertThrows(AccesRefuseException.class, () -> service.viserDaf(plan.getId()));
        assertFalse(plan.isVisaDaf());
        verify(plans, never()).save(any());
    }

    @Test
    @DisplayName("sans APPROUVER_PLAN_FORMATION_DG, pas d'approbation")
    void approbationRefusee() {
        plan.setVisaSdrh(true);
        plan.setVisaSdrhPar(UUID.randomUUID());
        plan.setVisaDaf(true);
        plan.setVisaDafPar(UUID.randomUUID());
        doThrow(new AccesRefuseException("refus")).when(utilsService).hasAnyPermission(Permissions.APPROUVER_PLAN_FORMATION_DG);
        assertThrows(AccesRefuseException.class, () -> service.approuverDg(plan.getId()));
        assertFalse(plan.isApprobationDg());
        verify(plans, never()).save(any());
    }

    @Test
    @DisplayName("chaque visa cite sa seule permission, et rien d'autre")
    void unePermissionParVisa() {
        service.viserSdrh(plan.getId());
        service.viserDaf(plan.getId());
        service.approuverDg(plan.getId());

        verify(utilsService).hasAnyPermission(Permissions.VISER_PLAN_FORMATION_SDRH);
        verify(utilsService).hasAnyPermission(Permissions.VISER_PLAN_FORMATION_DAF);
        verify(utilsService).hasAnyPermission(Permissions.APPROUVER_PLAN_FORMATION_DG);
        verify(utilsService, times(3)).hasAnyPermission(any(Permissions[].class));
        assertTrue(plan.isApprobationDg());
    }
}
