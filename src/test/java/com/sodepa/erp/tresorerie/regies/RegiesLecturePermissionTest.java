package com.sodepa.erp.tresorerie.regies;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.audit.application.usecase.AuditEventPublisher;
import com.sodepa.erp.configuration.parametres.application.ParametreConfigurationService;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.tresorerie.regies.application.RegiesTresorerieService;
import com.sodepa.erp.tresorerie.regies.infrastructure.repo.TresorerieRegieApprovisionnementRepository;
import com.sodepa.erp.tresorerie.regies.infrastructure.repo.TresorerieRegieDepenseRepository;
import com.sodepa.erp.tresorerie.regies.infrastructure.repo.TresorerieRegieRepository;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.application.WorkflowService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Lecture des régies (lot 3) : elle s'ouvrait avec VIEW_BUDGET, une permission
 * de l'ancien budget. Les quatre lectures exigent désormais VIEW_REGIE,
 * contrôlée dans le service.
 */
@ExtendWith(MockitoExtension.class)
class RegiesLecturePermissionTest {

    @Mock private TresorerieRegieRepository regieRepository;
    @Mock private TresorerieRegieApprovisionnementRepository approvRepository;
    @Mock private TresorerieRegieDepenseRepository depenseRepository;
    @Mock private ParametreConfigurationService configService;
    @Mock private WorkflowService workflowService;
    @Mock private UtilsService utilsService;
    @Mock private AuditEventPublisher auditEventPublisher;

    private RegiesTresorerieService service;

    @BeforeEach
    void preparer() {
        service = new RegiesTresorerieService(regieRepository, approvRepository, depenseRepository,
                configService, workflowService, utilsService, new ObjectMapper(), auditEventPublisher, null, null, null);
    }

    @Test
    @DisplayName("sans VIEW_REGIE, aucune des quatre lectures n'aboutit")
    void lecturesRefusees() {
        doThrow(new AccesRefuseException("refus")).when(utilsService).hasPermission(Permissions.VIEW_REGIE);
        List<Executable> lectures = List.of(
                () -> service.listerRegies(),
                () -> service.obtenirRegie(UUID.randomUUID()),
                () -> service.listerApprovisionnements(null),
                () -> service.listerDepenses(null, Pageable.ofSize(20)));
        for (Executable lecture : lectures) {
            assertThrows(AccesRefuseException.class, lecture);
        }
        verify(utilsService, times(4)).hasPermission(Permissions.VIEW_REGIE);
        verifyNoInteractions(regieRepository, approvRepository, depenseRepository);
    }

    @Test
    @DisplayName("avec VIEW_REGIE, la liste des régies se lit")
    void lectureAcceptee() {
        when(regieRepository.findAll(any(Sort.class))).thenReturn(List.of());
        assertTrue(service.listerRegies().isEmpty());
        verify(utilsService).hasPermission(Permissions.VIEW_REGIE);
    }
}
