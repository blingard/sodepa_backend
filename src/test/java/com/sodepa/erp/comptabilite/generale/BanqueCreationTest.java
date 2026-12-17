package com.sodepa.erp.comptabilite.generale;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.comptabilite.generale.application.inputs.CreateBankInput;
import com.sodepa.erp.comptabilite.generale.application.inputs.ValidateOrRejectSubmissionInput;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.BankAdapter;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.regles.RegleCreationBanque;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.BanqueEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.event.BankEventInput;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.BanqueRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.CompteRepository;
import com.sodepa.erp.share.CurrentUserAuthenticationToken;
import com.sodepa.erp.share.FileStorageService;
import com.sodepa.erp.share.MakerCheckerOutput;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.doublons.Constat;
import com.sodepa.erp.share.doublons.CreationContesteeException;
import com.sodepa.erp.share.doublons.GenerateurDeCodes;
import com.sodepa.erp.share.doublons.Ressemblance;
import com.sodepa.erp.share.doublons.SignalementDoublon;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.user.application.outputs.UserRecordSmartOutput;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.workflow.application.WorkflowService;
import com.sodepa.erp.workflow.application.WorkflowStateService;
import com.sodepa.erp.workflow.application.creation.ControleCreation;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowOperationEnAttenteRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

/**
 * Création d'une banque : code attribué par le système, doublon probable sur
 * le nom (en base, dans les demandes, dans les saisies de circuit), compte
 * vérifié, et logo qui ne reste pas dans MinIO sans banque pour le porter.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BanqueCreationTest {

    private static final String LOGO = "http://minio:9000/sodepa/bank/images/boa.png";
    private static final String CLE = "bank/images/boa.png";

    @Mock private WorkflowService workflowService;
    @Mock private WorkflowStateService workflowStateService;
    @Mock private FileStorageService fichiers;
    @Mock private BanqueRepository banqueRepository;
    @Mock private CompteRepository compteRepository;
    @Mock private ObjectMapper objectMapper;
    @Mock private UtilsService utilsService;
    @Mock private MakerCheckerRequestJpaRepo demandes;
    @Mock private WorkflowOperationEnAttenteRepository saisies;
    @Mock private GenerateurDeCodes codes;

    private BankAdapter banques;

    private final CreateBankInput saisie = new CreateBankInput("Bank of Africa", "521100",
            new MockMultipartFile("logo", "boa.png", "image/png", new byte[]{1, 2, 3}), null);

    @BeforeEach
    void preparer() {
        banques = new BankAdapter(workflowService, workflowStateService, fichiers, banqueRepository, compteRepository,
                objectMapper, utilsService, new ControleCreation(demandes, saisies),
                new RegleCreationBanque(banqueRepository, compteRepository), codes);
        when(compteRepository.existsByCode("521100")).thenReturn(true);
        when(fichiers.storeFileImage(any(), anyString())).thenReturn(LOGO);
        when(utilsService.getCurrentUser()).thenReturn(connecte(UUID.randomUUID()));
    }

    @AfterEach
    void fermerLaTransaction() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    @DisplayName("une banque de même nom, aux accents et à la casse près, demande un motif ; rien n'est déposé ni soumis")
    void memeNomSansMotif() {
        UUID existante = UUID.randomUUID();
        when(banqueRepository.memeNom("bank of africa")).thenReturn(List.<Object[]>of(new Object[]{existante.toString(), "BQ-2026-0001 — BANK OF AFRICA"}));

        CreationContesteeException e = assertThrows(CreationContesteeException.class, () -> banques.initCreateBank(
                new CreateBankInput("  Bánk of   AFRICA ", "521100", null, null)));

        assertEquals(Constat.DOUBLON_PROBABLE, e.getCode());
        assertEquals(HttpStatus.CONFLICT, e.getStatus());
        Constat constat = e.getVerification().constats().getFirst();
        assertEquals("name", constat.champ());
        assertEquals(existante.toString(), constat.ressemblances().getFirst().id());
        verifyNoInteractions(fichiers, workflowService);
    }

    @Test
    @DisplayName("une demande en attente de même nom est signalée, avec son circuit")
    void memeNomEnAttente() {
        UUID demande = UUID.randomUUID();
        UUID circuit = UUID.randomUUID();
        when(demandes.creationsEnAttenteAvecCle("BANQUE", "bank of africa"))
                .thenReturn(List.<Object[]>of(new Object[]{demande.toString(), circuit.toString()}));

        CreationContesteeException e = assertThrows(CreationContesteeException.class, () -> banques.initCreateBank(saisie));

        Ressemblance r = e.getVerification().ressemblances().getFirst();
        assertEquals(Ressemblance.DEMANDE, r.origine());
        assertEquals(circuit, r.instanceId());
        verifyNoInteractions(fichiers);
    }

    @Test
    @DisplayName("une banque saisie dans un circuit, pas encore créée, est signalée aussi")
    void memeNomDansUnCircuit() {
        when(saisies.creationsEnAttenteAvecCle(eq("BANQUE"), eq("bank of africa"), any()))
                .thenReturn(List.<Object[]>of(new Object[]{UUID.randomUUID().toString(), UUID.randomUUID().toString()}));

        CreationContesteeException e = assertThrows(CreationContesteeException.class, () -> banques.initCreateBank(saisie));

        assertEquals(Ressemblance.SAISIE_CIRCUIT, e.getVerification().ressemblances().getFirst().origine());
    }

    @Test
    @DisplayName("avec un motif, la demande part en validation et garde sa clé, son motif et la ressemblance")
    void memeNomAvecMotif() {
        when(banqueRepository.memeNom("bank of africa")).thenReturn(List.<Object[]>of(new Object[]{UUID.randomUUID().toString(), "BOA"}));

        banques.initCreateBank(new CreateBankInput("Bank of Africa", "521100", null, "Agence distincte à Garoua"));

        ArgumentCaptor<SignalementDoublon> signalement = ArgumentCaptor.forClass(SignalementDoublon.class);
        verify(workflowService).submitChange(eq(MakerCheckerEntityName.BANQUE), anyString(), any(),
                eq(MakerCheckerOperationType.CREATE), isNull(), signalement.capture());
        assertEquals("bank of africa", signalement.getValue().cle());
        assertEquals("Agence distincte à Garoua", signalement.getValue().motif());
        assertEquals(1, signalement.getValue().ressemblances().size());
    }

    @Test
    @DisplayName("un compte absent du plan est refusé sous son champ, avant tout dépôt de logo")
    void compteInconnu() {
        CreationContesteeException e = assertThrows(CreationContesteeException.class, () -> banques.initCreateBank(
                new CreateBankInput("Afriland", "999999", null, null)));

        assertEquals("COMPTE_INTROUVABLE", e.getCode());
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        assertEquals("accountAccountingCode", e.getVerification().constats().getFirst().champ());
        verifyNoInteractions(fichiers);
    }

    @Test
    @DisplayName("la vérification renvoie les constats sans rien écrire")
    void verificationSansEcriture() {
        when(banqueRepository.memeNom("bank of africa")).thenReturn(List.<Object[]>of(new Object[]{UUID.randomUUID().toString(), "BOA"}));

        var verification = banques.verifierCreation(new CreateBankInput("Bank of Africa", "999999", null, null));

        assertTrue(verification.refusee());
        assertTrue(verification.doublonProbable());
        assertEquals(2, verification.constats().size());
        verifyNoInteractions(fichiers, workflowService);
    }

    @Test
    @DisplayName("le logo déposé est retiré de MinIO si la soumission est annulée, gardé si elle aboutit")
    void logoRetireSiAnnulation() {
        TransactionSynchronizationManager.initSynchronization();

        banques.initCreateBank(saisie);

        TransactionSynchronizationManager.getSynchronizations()
                .forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));
        verify(fichiers, never()).deleteFile(anyString());
        TransactionSynchronizationManager.getSynchronizations()
                .forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        verify(fichiers).deleteFile(CLE);
    }

    @Test
    @DisplayName("une création rejetée retire son logo, une fois le rejet enregistré")
    void logoRetireAuRejet() {
        when(workflowService.findById(any(), eq(MakerCheckerEntityName.BANQUE))).thenReturn(demande());
        TransactionSynchronizationManager.initSynchronization();

        banques.validateOrReject(decision(MakerCheckerStatus.REJECTED));

        verify(fichiers, never()).deleteFile(anyString());
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        verify(fichiers).deleteFile(CLE);
    }

    @Test
    @DisplayName("une demande expirée retire son logo")
    void logoRetireAExpiration() {
        MakerCheckerOutput demande = demande();
        when(workflowService.findById(any(), eq(MakerCheckerEntityName.BANQUE))).thenReturn(demande);
        doThrow(new ConflitMetierException("DEMANDE_EXPIREE", "expirée"))
                .when(workflowService).validate(demande.id(), demande.createdAt(), demande.expiredAt());

        assertThrows(ConflitMetierException.class, () -> banques.validateOrReject(decision(MakerCheckerStatus.ACCEPTED)));

        verify(fichiers).deleteFile(CLE);
    }

    @Test
    @DisplayName("à l'acceptation, la banque reçoit le code attribué par le système")
    void codeAttribueALaCreation() {
        MakerCheckerOutput demande = demande();
        when(workflowService.findById(any(), eq(MakerCheckerEntityName.BANQUE))).thenReturn(demande);
        when(objectMapper.convertValue(demande.payload(), BankEventInput.class)).thenReturn(new BankEventInput(
                UUID.fromString(demande.entityPk()), null, "Bank of Africa", "521100", LOGO, true, null));
        when(codes.attribuer(eq("BQ"), eq("seq_code_banque"), any())).thenReturn("BQ-2026-0007");

        banques.validateOrReject(decision(MakerCheckerStatus.ACCEPTED));

        ArgumentCaptor<BanqueEntity> banque = ArgumentCaptor.forClass(BanqueEntity.class);
        verify(banqueRepository).save(banque.capture());
        assertEquals("BQ-2026-0007", banque.getValue().getCode());
    }

    @Test
    @DisplayName("à l'acceptation, un compte disparu entre-temps empêche la création")
    void compteDisparuALaCreation() {
        MakerCheckerOutput demande = demande();
        when(workflowService.findById(any(), eq(MakerCheckerEntityName.BANQUE))).thenReturn(demande);
        when(objectMapper.convertValue(demande.payload(), BankEventInput.class)).thenReturn(new BankEventInput(
                UUID.fromString(demande.entityPk()), null, "Bank of Africa", "521100", LOGO, true, null));
        when(compteRepository.existsByCode("521100")).thenReturn(false);

        CreationContesteeException e = assertThrows(CreationContesteeException.class,
                () -> banques.validateOrReject(decision(MakerCheckerStatus.ACCEPTED)));

        assertEquals("COMPTE_INTROUVABLE", e.getCode());
        verify(banqueRepository, never()).save(any());
    }

    private static MakerCheckerOutput demande() {
        return MakerCheckerOutput.builder().id(UUID.randomUUID()).entityName(MakerCheckerEntityName.BANQUE)
                .entityPk(UUID.randomUUID().toString())
                .maker(new UserRecordSmartOutput(UUID.randomUUID(), "Saisie", "", true))
                .status(MakerCheckerStatus.PENDING).payload(Map.of("nom", "Bank of Africa", "logo", LOGO))
                .createdAt(Instant.now()).expiredAt(Instant.now().plusSeconds(3600))
                .checkerOperationType(MakerCheckerOperationType.CREATE).build();
    }

    private static ValidateOrRejectSubmissionInput decision(MakerCheckerStatus statut) {
        return new ValidateOrRejectSubmissionInput(UUID.randomUUID(), statut, null, null);
    }

    private static CurrentUserAuthenticationToken connecte(UUID id) {
        return new CurrentUserAuthenticationToken("moi", null, new UserData("moi", "Moi", id.toString(), Set.of(),
                "moi@sodepa.cm", Set.of(), "s", "j", UUID.randomUUID().toString(), Set.of()));
    }
}
