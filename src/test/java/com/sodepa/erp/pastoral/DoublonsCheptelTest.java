package com.sodepa.erp.pastoral;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.achats.DoublonsAchatsTest;
import com.sodepa.erp.configuration.parametres.application.ParametreConfigurationService;
import com.sodepa.erp.pastoral.application.CheptelService;
import com.sodepa.erp.pastoral.infrastructure.adapter.regles.RegleCreationHerdComposition;
import com.sodepa.erp.pastoral.infrastructure.adapter.regles.RegleCreationNaissance;
import com.sodepa.erp.pastoral.infrastructure.entities.PastoralBovinEntity;
import com.sodepa.erp.pastoral.infrastructure.entities.PastoralCategorieCheptelEntity;
import com.sodepa.erp.pastoral.infrastructure.entities.PastoralRanchEntity;
import com.sodepa.erp.pastoral.infrastructure.entities.SexeBovin;
import com.sodepa.erp.pastoral.infrastructure.repo.PastoralBovinRepository;
import com.sodepa.erp.pastoral.infrastructure.repo.PastoralCategorieCheptelRepository;
import com.sodepa.erp.pastoral.infrastructure.repo.PastoralHerdCompositionRepository;
import com.sodepa.erp.pastoral.infrastructure.repo.PastoralRanchRepository;
import com.sodepa.erp.pastoral.presentation.requests.EnregistrerNaissanceRequest;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constat;
import com.sodepa.erp.share.doublons.CreationContesteeException;
import com.sodepa.erp.share.doublons.SignalementDoublon;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.application.WorkflowService;
import com.sodepa.erp.workflow.application.creation.ControleCreation;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowOperationEnAttenteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

/**
 * Doublons et matricules du cheptel (lot 4) : naissance et inventaire
 * (herd composition). Une mère introuvable est refusée sous son champ (400),
 * la même mère au même ranch le même jour est un doublon probable à motiver,
 * le matricule de boucle est attribué à la création réelle.
 */
class DoublonsCheptelTest {

    private static final LocalDate HIER = LocalDate.now().minusDays(1);

    private final PastoralRanchRepository ranches = mock(PastoralRanchRepository.class);
    private final PastoralBovinRepository bovins = mock(PastoralBovinRepository.class);
    private final PastoralHerdCompositionRepository inventaires = mock(PastoralHerdCompositionRepository.class);
    private final PastoralCategorieCheptelRepository categories = mock(PastoralCategorieCheptelRepository.class);
    private final WorkflowService workflow = mock(WorkflowService.class);
    private final UtilsService utils = mock(UtilsService.class);
    /** Les paramètres valent leur valeur par défaut. */
    private final ParametreConfigurationService parametres = mock(ParametreConfigurationService.class,
            inv -> inv.getArguments().length == 2 && inv.getMethod().getReturnType().isInstance(inv.getArgument(1))
                    ? inv.getArgument(1) : RETURNS_DEFAULTS.answer(inv));
    private final UUID ranchId = UUID.randomUUID();

    private CheptelService service;

    @BeforeEach
    void preparer() {
        ControleCreation controle = new ControleCreation(mock(MakerCheckerRequestJpaRepo.class),
                mock(WorkflowOperationEnAttenteRepository.class));
        service = DoublonsAchatsTest.construire(CheptelService.class, ranches, bovins, inventaires, categories, parametres,
                workflow, utils, new ObjectMapper().findAndRegisterModules(), controle,
                new RegleCreationNaissance(bovins, ranches), new RegleCreationHerdComposition(inventaires, ranches));
        when(workflow.submitChange(any(), anyString(), anyMap(), any(), any(), any())).thenReturn(UUID.randomUUID());
        when(ranches.findById(ranchId)).thenReturn(Optional.of(
                PastoralRanchEntity.builder().id(ranchId).code("RANCH_NDOKAYO").nom("Ranch de Ndokayo").build()));
        when(categories.findByCode("VEAUX")).thenReturn(Optional.of(
                PastoralCategorieCheptelEntity.builder().valeurForfaitaireBareme(new BigDecimal("150000")).build()));
    }

    @Test
    @DisplayName("BOVIN_NAISSANCE : mère introuvable sous mereBoucle (400) ; même mère, même jour : doublon probable motivé")
    void naissance() {
        CreationContesteeException refus = assertThrows(CreationContesteeException.class,
                () -> service.enregistrerNaissance(naissance(null)));
        assertEquals(HttpStatus.BAD_REQUEST, refus.getStatus());
        assertEquals("MERE_INTROUVABLE", refus.getCode());
        assertEquals("mereBoucle", refus.getVerification().constats().getFirst().champ());

        when(bovins.findByMatriculeBoucle("SDP-NDK-2024-0007")).thenReturn(Optional.of(
                PastoralBovinEntity.builder().matriculeBoucle("SDP-NDK-2024-0007").sexe(SexeBovin.FEMELLE).build()));
        when(bovins.memeNaissance(ranchId.toString(), CleMetier.normaliser("SDP-NDK-2024-0007"), HIER.toString()))
                .thenReturn(List.<Object[]>of(new Object[]{UUID.randomUUID().toString(), "SDP-NDOKAYO-2026-0012"}));
        assertEquals(Constat.DOUBLON_PROBABLE, assertThrows(CreationContesteeException.class,
                () -> service.enregistrerNaissance(naissance(null))).getCode());

        assertEquals(1, service.verifierCreationNaissance(naissance(null)).ressemblances().size());
        verify(utils, atLeastOnce()).hasPermission(Permissions.CREATE_BOVIN);

        service.enregistrerNaissance(naissance("Jumeaux"));
        verify(workflow).submitChange(eq(MakerCheckerEntityName.BOVIN_NAISSANCE), anyString(),
                argThat(charge -> !charge.containsKey("matriculeBoucle") && !charge.containsKey("motifDoublon")),
                eq(MakerCheckerOperationType.CREATE), isNull(),
                argThat((SignalementDoublon d) -> d != null && "Jumeaux".equals(d.motif())));
    }

    @Test
    @DisplayName("BOVIN_NAISSANCE : matricule de boucle SDP-<ranch>-AAAA-NNNN attribué à la création réelle")
    void matriculeALaCreation() {
        when(bovins.save(any())).thenAnswer(inv -> inv.getArgument(0));
        service.enregistrerNaissanceDepuisCircuit(EnregistrerNaissanceRequest.builder().ranchId(ranchId)
                .sexe(SexeBovin.MALE).dateNaissance(HIER).build());

        ArgumentCaptor<PastoralBovinEntity> cree = ArgumentCaptor.forClass(PastoralBovinEntity.class);
        verify(bovins).save(cree.capture());
        assertTrue(cree.getValue().getMatriculeBoucle().matches("SDP-NDOKAYO-" + HIER.getYear() + "-\\d{4,}"),
                cree.getValue().getMatriculeBoucle());
    }

    @Test
    @DisplayName("HERD_COMPOSITION : inventaire déjà établi pour le ranch et l'exercice — doublon probable, 409 sans motif")
    void inventaire() {
        int annee = LocalDate.now().getYear();
        when(inventaires.memeInventaire(ranchId.toString(), String.valueOf(annee)))
                .thenReturn(List.<Object[]>of(new Object[]{UUID.randomUUID().toString(), "Inventaire " + annee}));

        CreationContesteeException refus = assertThrows(CreationContesteeException.class,
                () -> service.genererHerdComposition(ranchId, annee));
        assertEquals(HttpStatus.CONFLICT, refus.getStatus());
        assertEquals("anneeExercice", refus.getVerification().constats().getFirst().champ());

        service.genererHerdComposition(ranchId, annee, "Recomptage après transhumance");
        verify(workflow).submitChange(eq(MakerCheckerEntityName.HERD_COMPOSITION), anyString(), anyMap(),
                eq(MakerCheckerOperationType.CREATE), isNull(),
                argThat((SignalementDoublon d) -> d != null && "Recomptage après transhumance".equals(d.motif())));
    }

    private EnregistrerNaissanceRequest naissance(String motif) {
        return EnregistrerNaissanceRequest.builder().ranchId(ranchId).sexe(SexeBovin.MALE).dateNaissance(HIER)
                .mereBoucle("SDP-NDK-2024-0007").motifDoublon(motif).build();
    }
}
