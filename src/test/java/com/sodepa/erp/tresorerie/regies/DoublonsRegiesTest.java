package com.sodepa.erp.tresorerie.regies;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.achats.DoublonsAchatsTest;
import com.sodepa.erp.configuration.parametres.application.ParametreConfigurationService;
import com.sodepa.erp.share.MakerCheckerOutput;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constat;
import com.sodepa.erp.share.doublons.CreationContesteeException;
import com.sodepa.erp.share.doublons.SignalementDoublon;
import com.sodepa.erp.comptabilite.generale.application.inputs.ValidateOrRejectSubmissionInput;
import com.sodepa.erp.tresorerie.regies.application.RegiesTresorerieService;
import com.sodepa.erp.tresorerie.regies.infrastructure.adapter.regles.RegleCreationApprovisionnementRegie;
import com.sodepa.erp.tresorerie.regies.infrastructure.adapter.regles.RegleCreationDepenseRegie;
import com.sodepa.erp.tresorerie.regies.infrastructure.entities.TresorerieRegieApprovisionnementEntity;
import com.sodepa.erp.tresorerie.regies.infrastructure.entities.TresorerieRegieEntity;
import com.sodepa.erp.tresorerie.regies.infrastructure.repo.TresorerieRegieApprovisionnementRepository;
import com.sodepa.erp.tresorerie.regies.infrastructure.repo.TresorerieRegieDepenseRepository;
import com.sodepa.erp.tresorerie.regies.infrastructure.repo.TresorerieRegieRepository;
import com.sodepa.erp.tresorerie.regies.presentation.requests.CreerDemandeApprovisionnementRequest;
import com.sodepa.erp.tresorerie.regies.presentation.requests.EnregistrerDepenseRegieRequest;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.workflow.application.WorkflowService;
import com.sodepa.erp.workflow.application.creation.ControleCreation;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowOperationEnAttenteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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
 * Doublons et numéros des régies (lot 4). Solde insuffisant, plafond et
 * régie inactive sont refusés sous leur champ (400, l'ancien 409 du solde
 * compris) ; une même dépense le même jour, ou une demande d'approvisionnement
 * de la même régie en attente de signatures, est un doublon probable à
 * motiver ; numéros attribués à la création réelle.
 */
class DoublonsRegiesTest {

    private static final LocalDate HIER = LocalDate.now().minusDays(1);

    private final TresorerieRegieRepository regies = mock(TresorerieRegieRepository.class);
    private final TresorerieRegieApprovisionnementRepository approvs = mock(TresorerieRegieApprovisionnementRepository.class);
    private final TresorerieRegieDepenseRepository depenses = mock(TresorerieRegieDepenseRepository.class);
    private final WorkflowService workflow = mock(WorkflowService.class);
    private final UtilsService utils = mock(UtilsService.class);
    private final com.sodepa.erp.budgetaire.ligne.application.LignesImputables lignesImputables =
            mock(com.sodepa.erp.budgetaire.ligne.application.LignesImputables.class);
    private final ParametreConfigurationService parametres = mock(ParametreConfigurationService.class,
            inv -> inv.getArguments().length == 2 && inv.getMethod().getReturnType().isInstance(inv.getArgument(1))
                    ? inv.getArgument(1) : RETURNS_DEFAULTS.answer(inv));
    private final UUID regieId = UUID.randomUUID();
    private TresorerieRegieEntity regie;

    private RegiesTresorerieService service;

    @BeforeEach
    void preparer() {
        ControleCreation controle = new ControleCreation(mock(MakerCheckerRequestJpaRepo.class),
                mock(WorkflowOperationEnAttenteRepository.class));
        service = DoublonsAchatsTest.construire(RegiesTresorerieService.class, regies, approvs, depenses, parametres, workflow,
                utils, new ObjectMapper().findAndRegisterModules(), controle,
                new RegleCreationApprovisionnementRegie(approvs, regies), new RegleCreationDepenseRegie(depenses, regies, parametres,
                        lignesImputables));
        when(workflow.submitChange(any(), anyString(), anyMap(), any(), any(), any())).thenReturn(UUID.randomUUID());
        regie = TresorerieRegieEntity.builder().id(regieId).code("REGIE_JAKIRI").nom("Régie de Jakiri").actif(true)
                .soldeActuelFcfa(new BigDecimal("80000")).plafondAutoriseFcfa(new BigDecimal("500000")).build();
        when(regies.findById(regieId)).thenReturn(Optional.of(regie));
    }

    @Test
    @DisplayName("REGIE_DEPENSE : solde insuffisant refusé sous montantDepenseFcfa en 400 ; même dépense le même jour : doublon motivé")
    void depense() {
        CreationContesteeException refus = assertThrows(CreationContesteeException.class,
                () -> service.enregistrerDepense(depense("90000", null)));
        assertEquals(HttpStatus.BAD_REQUEST, refus.getStatus());
        assertEquals("SOLDE_REGIE_INSUFFISANT", refus.getCode());
        assertEquals("montantDepenseFcfa", refus.getVerification().constats().getFirst().champ());

        when(depenses.memeDepense(regieId.toString(), CleMetier.normaliser("Garage central"), "30000", HIER.toString()))
                .thenReturn(List.<Object[]>of(new Object[]{UUID.randomUUID().toString(), "DEP-JAKIRI-2026-00003 — Garage central"}));
        assertEquals(Constat.DOUBLON_PROBABLE, assertThrows(CreationContesteeException.class,
                () -> service.enregistrerDepense(depense("30000.00", null))).getCode());

        service.enregistrerDepense(depense("30000", "Deux pleins le même jour, deux véhicules"));
        verify(workflow).submitChange(eq(MakerCheckerEntityName.REGIE_DEPENSE), anyString(),
                argThat(charge -> !charge.containsKey("numeroPiece") && !charge.containsKey("motifDoublon")),
                eq(MakerCheckerOperationType.CREATE), isNull(),
                argThat((SignalementDoublon d) -> d != null && d.ressemblances().size() == 1));
    }

    @Test
    @DisplayName("REGIE_APPROVISIONNEMENT : demande en attente de signatures — doublon probable ; numéro APPROV-<régie>-AAAA-NNNN à l'acceptation")
    void approvisionnement() {
        when(approvs.enAttenteMemeRegie(regieId.toString()))
                .thenReturn(List.<Object[]>of(new Object[]{UUID.randomUUID().toString(), "APPROV-JAKIRI-2026-0002 — 200000 FCFA"}));
        CreationContesteeException refus = assertThrows(CreationContesteeException.class,
                () -> service.creerDemandeApprovisionnement(approvisionnement(null)));
        assertEquals(HttpStatus.CONFLICT, refus.getStatus());
        assertEquals("regieId", refus.getVerification().constats().getFirst().champ());

        service.creerDemandeApprovisionnement(approvisionnement("Tournée de vaccination exceptionnelle"));
        verify(workflow).submitChange(eq(MakerCheckerEntityName.REGIE_APPROVISIONNEMENT), anyString(),
                argThat(charge -> !charge.containsKey("numeroDemande") && !charge.containsKey("motifDoublon")),
                eq(MakerCheckerOperationType.CREATE), isNull(),
                argThat((SignalementDoublon d) -> d != null && "Tournée de vaccination exceptionnelle".equals(d.motif())));

        // Acceptation : le numéro est attribué à ce moment.
        UUID demande = UUID.randomUUID();
        Map<String, Object> charge = new HashMap<>();
        charge.put("regieId", regieId.toString());
        charge.put("montantDemandeFcfa", "200000");
        charge.put("motifReapprovisionnement", "Mensuel");
        when(workflow.findById(demande, MakerCheckerEntityName.REGIE_APPROVISIONNEMENT)).thenReturn(MakerCheckerOutput.builder()
                .id(demande).entityName(MakerCheckerEntityName.REGIE_APPROVISIONNEMENT).entityPk(UUID.randomUUID().toString())
                .status(MakerCheckerStatus.PENDING).payload(charge).createdAt(Instant.now())
                .expiredAt(Instant.now().plus(1, ChronoUnit.DAYS)).checkerOperationType(MakerCheckerOperationType.CREATE).build());
        when(utils.getCurrentUserData()).thenReturn(new UserData("checker", "Checker", UUID.randomUUID().toString(),
                Set.of(), null, Set.of(), "s", "j", UUID.randomUUID().toString(), Set.of()));
        when(approvs.findByNumeroDemande(anyString())).thenReturn(Optional.empty());
        when(approvs.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.validateOrRejectApprovisionnement(new ValidateOrRejectSubmissionInput(demande, MakerCheckerStatus.ACCEPTED, null,
                MakerCheckerOperationType.CREATE));
        ArgumentCaptor<TresorerieRegieApprovisionnementEntity> cree = ArgumentCaptor.forClass(TresorerieRegieApprovisionnementEntity.class);
        verify(approvs).save(cree.capture());
        assertTrue(cree.getValue().getNumeroDemande().matches("APPROV-JAKIRI-" + LocalDate.now().getYear() + "-\\d{4,}"),
                cree.getValue().getNumeroDemande());
    }

    private EnregistrerDepenseRegieRequest depense(String montant, String motif) {
        return EnregistrerDepenseRegieRequest.builder().regieId(regieId).dateDepense(HIER).beneficiaire("Garage  CENTRAL")
                .motif("Carburant").montantDepenseFcfa(new BigDecimal(montant)).motifDoublon(motif).build();
    }

    private CreerDemandeApprovisionnementRequest approvisionnement(String motif) {
        return CreerDemandeApprovisionnementRequest.builder().regieId(regieId).montantDemandeFcfa(new BigDecimal("200000"))
                .motifReapprovisionnement("Mensuel").motifDoublon(motif).build();
    }
}
