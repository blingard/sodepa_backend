package com.sodepa.erp.paie;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.achats.DoublonsAchatsTest;
import com.sodepa.erp.paie.application.PaieService;
import com.sodepa.erp.paie.infrastructure.adapter.regles.RegleCreationPeriodePaie;
import com.sodepa.erp.paie.infrastructure.adapter.regles.RegleCreationVariablePaie;
import com.sodepa.erp.paie.infrastructure.entities.PeriodePaieEntity;
import com.sodepa.erp.paie.infrastructure.entities.StatutPeriodePaie;
import com.sodepa.erp.paie.infrastructure.repo.PeriodePaieRepository;
import com.sodepa.erp.paie.infrastructure.repo.VariablePaieRepository;
import com.sodepa.erp.paie.presentation.requests.AjouterVariablePaieRequest;
import com.sodepa.erp.paie.presentation.requests.CreerPeriodePaieRequest;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constat;
import com.sodepa.erp.share.doublons.CreationContesteeException;
import com.sodepa.erp.share.doublons.SignalementDoublon;
import com.sodepa.erp.share.doublons.VerificationCreation;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.workflow.application.WorkflowService;
import com.sodepa.erp.workflow.application.creation.ControleCreation;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowOperationEnAttenteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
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
 * Doublons de la paie (lot 4). La période de paie porte un code unique
 * ({@code AAAA-MM}) : un même mois est un doublon certain, refusé en 409 sans
 * dérogation possible. Une variable déjà saisie pour la même rubrique est un
 * doublon probable, à motiver ; une période fermée est refusée sous son champ.
 */
class DoublonsPaieTest {

    private final PeriodePaieRepository periodes = mock(PeriodePaieRepository.class);
    private final VariablePaieRepository variables = mock(VariablePaieRepository.class);
    private final EmployeRepository employes = mock(EmployeRepository.class);
    private final WorkflowService workflow = mock(WorkflowService.class);
    private final UtilsService utils = mock(UtilsService.class);

    private PaieService service;

    @BeforeEach
    void preparer() {
        ControleCreation controle = new ControleCreation(mock(MakerCheckerRequestJpaRepo.class),
                mock(WorkflowOperationEnAttenteRepository.class));
        service = DoublonsAchatsTest.construire(PaieService.class, periodes, variables, employes, workflow, utils,
                new ObjectMapper().findAndRegisterModules(), controle, new RegleCreationPeriodePaie(periodes),
                new RegleCreationVariablePaie(variables, periodes, employes));
        when(workflow.submitChange(any(), anyString(), anyMap(), any(), any(), any())).thenReturn(UUID.randomUUID());
    }

    @Test
    @DisplayName("PAIE_PERIODE : même mois déjà ouvert — doublon certain sous « mois », 409, rien n'est soumis")
    void periodeDoublonCertain() {
        UUID existante = UUID.randomUUID();
        when(periodes.findByCode("2026-03")).thenReturn(Optional.of(PeriodePaieEntity.builder().id(existante).code("2026-03").build()));

        CreationContesteeException refus = assertThrows(CreationContesteeException.class,
                () -> service.creerPeriode(new CreerPeriodePaieRequest(2026, 3)));
        assertEquals(HttpStatus.CONFLICT, refus.getStatus());
        assertEquals(Constat.DOUBLON_CERTAIN, refus.getCode());
        assertEquals("mois", refus.getVerification().constats().getFirst().champ());
        verify(workflow, never()).submitChange(any(), anyString(), anyMap(), any(), any(), any());

        VerificationCreation verification = service.verifierCreationPeriode(new CreerPeriodePaieRequest(2026, 3));
        assertEquals(existante.toString(), verification.ressemblances().getFirst().id());

        service.creerPeriode(new CreerPeriodePaieRequest(2026, 4));
        verify(workflow).submitChange(eq(MakerCheckerEntityName.PAIE_PERIODE), anyString(),
                argThat(charge -> "2026-04".equals(charge.get("code"))), eq(MakerCheckerOperationType.CREATE), isNull(), any());
    }

    @Test
    @DisplayName("PAIE_VARIABLE : période clôturée refusée sous periodeId (400) ; même rubrique : doublon probable motivé")
    void variable() {
        UUID periodeId = UUID.randomUUID();
        UUID employeId = UUID.randomUUID();
        PeriodePaieEntity periode = PeriodePaieEntity.builder().id(periodeId).code("2026-05").statut(StatutPeriodePaie.CLOTUREE).build();
        when(periodes.findById(periodeId)).thenReturn(Optional.of(periode));
        when(employes.existsById(employeId)).thenReturn(true);
        when(employes.findById(employeId)).thenReturn(Optional.of(EmployeEntity.builder().id(employeId).matricule("EMP-0001").build()));

        CreationContesteeException refus = assertThrows(CreationContesteeException.class,
                () -> service.ajouterVariable(periodeId, variable(employeId, null)));
        assertEquals(HttpStatus.BAD_REQUEST, refus.getStatus());
        assertEquals("PERIODE_PAIE_FERMEE", refus.getCode());
        assertEquals("periodeId", refus.getVerification().constats().getFirst().champ());

        periode.setStatut(StatutPeriodePaie.OUVERTE);
        when(variables.memeRubrique(periodeId.toString(), employeId.toString(), CleMetier.normaliser("PRIME_RISQUE")))
                .thenReturn(List.<Object[]>of(new Object[]{UUID.randomUUID().toString(), "PRIME_RISQUE — 25 000"}));
        assertEquals(Constat.DOUBLON_PROBABLE, assertThrows(CreationContesteeException.class,
                () -> service.ajouterVariable(periodeId, variable(employeId, null))).getCode());

        service.ajouterVariable(periodeId, variable(employeId, "Seconde mission à risque ce mois-ci"));
        verify(workflow).submitChange(eq(MakerCheckerEntityName.PAIE_VARIABLE), anyString(),
                argThat(charge -> !charge.containsKey("motifDoublon")), eq(MakerCheckerOperationType.CREATE), isNull(),
                argThat((SignalementDoublon d) -> d != null && d.ressemblances().size() == 1
                        && "Seconde mission à risque ce mois-ci".equals(d.motif())));
    }

    private static AjouterVariablePaieRequest variable(UUID employeId, String motif) {
        return AjouterVariablePaieRequest.builder().employeId(employeId).codeRubrique("PRIME_RISQUE")
                .libelle("Prime de risque").montant(new BigDecimal("25000")).motifDoublon(motif).build();
    }
}
