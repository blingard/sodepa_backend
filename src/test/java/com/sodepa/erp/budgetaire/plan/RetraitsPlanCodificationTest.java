package com.sodepa.erp.budgetaire.plan;

import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.repo.ElementProgrammatiqueRepository;
import com.sodepa.erp.budgetaire.plan.infrastructure.adapter.RetraitsPlanCodification;
import com.sodepa.erp.budgetaire.plan.infrastructure.entities.EtatPlanVersion;
import com.sodepa.erp.budgetaire.plan.infrastructure.entities.PlanVersionEntity;
import com.sodepa.erp.budgetaire.plan.infrastructure.repo.PlanVersionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Application des retraits programmés par un plan de codification validé
 * (US-BUD-106, D6) : à sa date d'effet, l'élément retiré est désactivé, avec
 * la référence du plan qui l'a décidé.
 */
@ExtendWith(MockitoExtension.class)
class RetraitsPlanCodificationTest {

    private static final Clock HORLOGE = Clock.fixed(Instant.parse("2027-01-01T00:10:00Z"), ZoneId.of("Africa/Douala"));
    private static final String VALIDATEUR = "22222222-2222-2222-2222-222222222222";

    @Mock private ElementProgrammatiqueRepository elementRepository;
    @Mock private PlanVersionRepository versionRepository;
    @Mock private PlatformTransactionManager transactions;

    private RetraitsPlanCodification retraits;

    @BeforeEach
    void preparer() {
        retraits = new RetraitsPlanCodification(elementRepository, versionRepository, HORLOGE, transactions);
    }

    @Test
    @DisplayName("un retrait échu désactive l'élément au nom du validateur du plan, motif à l'appui")
    void appliqueLesRetraitsEchus() {
        PlanVersionEntity version = PlanVersionEntity.builder().id(UUID.randomUUID()).referenceSignature("DG/2026/118")
                .dateEffet(LocalDate.of(2027, 1, 1)).etat(EtatPlanVersion.VALIDEE).validePar(VALIDATEUR).build();
        ElementProgrammatiqueEntity element = ElementProgrammatiqueEntity.builder().id(UUID.randomUUID())
                .code("P01-A01-02").niveau(NiveauProgrammatique.ACTIVITE).libelle("Déparasitage").actif(true)
                .retraitPrevuLe(LocalDate.of(2027, 1, 1)).retraitVersionId(version.getId()).build();
        when(elementRepository.findByActifTrueAndRetraitPrevuLeLessThanEqual(LocalDate.of(2027, 1, 1)))
                .thenReturn(List.of(element));
        when(versionRepository.findAllById(List.of(version.getId()))).thenReturn(List.of(version));

        assertEquals(1, retraits.appliquerEchus());

        assertFalse(element.isActif());
        assertEquals("Retiré par le plan de codification n° DG/2026/118, en vigueur le 01/01/2027.",
                element.getMotifDesactivation());
        assertEquals(VALIDATEUR, element.getModifiePar());
        assertEquals(HORLOGE.instant(), element.getModifieLe());
        verify(elementRepository).saveAll(List.of(element));
    }

    @Test
    @DisplayName("rien d'échu, rien d'écrit")
    void rienAAppliquer() {
        when(elementRepository.findByActifTrueAndRetraitPrevuLeLessThanEqual(any())).thenReturn(List.of());

        assertEquals(0, retraits.appliquerEchus());

        verify(elementRepository, never()).saveAll(any());
    }
}
