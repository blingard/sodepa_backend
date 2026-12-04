package com.sodepa.erp.comptabilite.analytique;

import com.sodepa.erp.comptabilite.analytique.application.usecase.AnalytiqueUseCase;
import com.sodepa.erp.comptabilite.analytique.application.usecase.CleRepartitionUseCase;
import com.sodepa.erp.comptabilite.analytique.application.usecase.ReportingAnalytiqueUseCase;
import com.sodepa.erp.comptabilite.analytique.infrastructure.repo.AxeAnalytiqueRepository;
import com.sodepa.erp.comptabilite.analytique.infrastructure.repo.CleRepartitionRepository;
import com.sodepa.erp.comptabilite.analytique.infrastructure.repo.SectionAnalytiqueRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.EcritureRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.LigneEcritureRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Analytique (lot 3) : ses routes s'ouvraient avec les permissions d'écriture
 * comptable ou celles de l'ancien budget. Lire exige désormais
 * VIEW_ANALYTIQUE, écrire MANAGE_ANALYTIQUE, contrôlées dans les cas
 * d'utilisation, qui portent la logique.
 */
@ExtendWith(MockitoExtension.class)
class AnalytiquePermissionsTest {

    @Mock private UtilsService utilsService;
    @Mock private AxeAnalytiqueRepository axeRepository;
    @Mock private SectionAnalytiqueRepository sectionRepository;
    @Mock private LigneEcritureRepository ligneRepository;
    @Mock private CleRepartitionRepository cleRepository;
    @Mock private EcritureRepository ecritureRepository;

    private AnalytiqueUseCase analytique;
    private CleRepartitionUseCase cles;
    private ReportingAnalytiqueUseCase reporting;

    @BeforeEach
    void preparer() {
        analytique = new AnalytiqueUseCase(utilsService, axeRepository, sectionRepository, ligneRepository);
        cles = new CleRepartitionUseCase(utilsService, cleRepository, sectionRepository, ligneRepository);
        reporting = new ReportingAnalytiqueUseCase(utilsService, ecritureRepository, sectionRepository);
    }

    @Test
    @DisplayName("sans MANAGE_ANALYTIQUE, aucune des sept écritures n'aboutit")
    void ecrituresRefusees() {
        doThrow(new AccesRefuseException("refus")).when(utilsService).hasPermission(Permissions.MANAGE_ANALYTIQUE);
        List<Executable> ecritures = List.of(
                () -> analytique.creerAxe(null),
                () -> analytique.modifierStatutAxe(UUID.randomUUID(), false),
                () -> analytique.creerSection(UUID.randomUUID(), null),
                () -> analytique.modifierStatutSection(UUID.randomUUID(), false),
                () -> analytique.ventilerLigne(UUID.randomUUID(), List.of()),
                () -> cles.creerCle(null),
                () -> cles.appliquerCle(UUID.randomUUID(), UUID.randomUUID()));
        for (Executable ecriture : ecritures) {
            assertThrows(AccesRefuseException.class, ecriture);
        }
        verify(utilsService, times(7)).hasPermission(Permissions.MANAGE_ANALYTIQUE);
        verifyNoInteractions(axeRepository, sectionRepository, ligneRepository, cleRepository);
    }

    @Test
    @DisplayName("sans VIEW_ANALYTIQUE, aucune des six lectures n'aboutit")
    void lecturesRefusees() {
        doThrow(new AccesRefuseException("refus")).when(utilsService).hasPermission(Permissions.VIEW_ANALYTIQUE);
        LocalDate debut = LocalDate.of(2026, 1, 1);
        LocalDate fin = LocalDate.of(2026, 12, 31);
        List<Executable> lectures = List.of(
                () -> analytique.listerAxes(),
                () -> analytique.listerSectionsParAxe(UUID.randomUUID()),
                () -> cles.listerCles(),
                () -> reporting.genererGrandLivreAnalytique(debut, fin),
                () -> reporting.genererBalanceAnalytique(debut, fin),
                () -> reporting.genererCompteResultatAnalytique(UUID.randomUUID(), 2026));
        for (Executable lecture : lectures) {
            assertThrows(AccesRefuseException.class, lecture);
        }
        verify(utilsService, times(6)).hasPermission(Permissions.VIEW_ANALYTIQUE);
        verifyNoInteractions(axeRepository, sectionRepository, cleRepository, ecritureRepository);
    }

    @Test
    @DisplayName("avec VIEW_ANALYTIQUE, la liste des axes se lit")
    void lectureAcceptee() {
        when(axeRepository.findAll()).thenReturn(List.of());
        assertTrue(analytique.listerAxes().isEmpty());
        verify(utilsService).hasPermission(Permissions.VIEW_ANALYTIQUE);
    }
}
