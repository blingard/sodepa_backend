package com.sodepa.erp.comptabilite.generale;

import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.EcritureAdapter;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.EcritureEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.JournalEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.LigneEcritureEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.PeriodeComptableEntity;
import com.sodepa.erp.utils.StatutEcriture;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.CompteRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.EcritureRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.PeriodeComptableRepository;
import com.sodepa.erp.share.CurrentUserAuthenticationToken;
import com.sodepa.erp.share.MakerCheckerOutput;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.user.application.outputs.UserRecordSmartOutput;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.workflow.application.WorkflowService;
import com.sodepa.erp.workflow.application.WorkflowStateService;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowInstanceEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** « Valider » une écriture : jamais par son auteur, jamais à la place d'un circuit en cours. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EcritureValidationTest {

    @Mock private EcritureRepository ecritures;
    @Mock private CompteRepository comptes;
    @Mock private ApplicationEventPublisher evenements;
    @Mock private UtilsService utilsService;
    @Mock private com.sodepa.erp.comptabilite.generale.infrastructure.adapter.user.UserAdapterInterface annuaire;
    @Mock private WorkflowService workflowService;
    @Mock private WorkflowStateService etats;
    @Mock private MakerCheckerRequestJpaRepo demandes;

    @InjectMocks private EcritureAdapter adapter;

    private final UUID auteur = UUID.randomUUID();
    private final UUID id = UUID.randomUUID();
    private final MakerCheckerRequestEntity demande = new MakerCheckerRequestEntity();
    private EcritureEntity ecriture;

    @BeforeEach
    void preparer() {
        ecriture = EcritureEntity.builder().id(id).numeroPiece("P1").libelle("Achat").dateComptable(LocalDate.of(2026, 3, 15))
                .journal(JournalEntity.builder().id(UUID.randomUUID()).code(com.sodepa.erp.utils.CodeJournal.HA).actif(true).build())
                .statut(StatutEcriture.SOUMIS).build();
        ecriture.addLigne(ligne("601100", "100", "0"));
        ecriture.addLigne(ligne("401100", "0", "100"));
        when(ecritures.findById(id)).thenReturn(Optional.of(ecriture));
        when(ecritures.save(any())).thenAnswer(i -> i.getArgument(0));
        when(comptes.existsByCode(any())).thenReturn(true);

        demande.setId(UUID.randomUUID());
        demande.setEntityName(MakerCheckerEntityName.ECRITURE);
        demande.setEntityPk(id.toString());
        demande.setStatus(MakerCheckerStatus.PENDING);
        demande.setCheckerOperationType(MakerCheckerOperationType.UPDATE);
        when(demandes.findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(
                id.toString(), MakerCheckerEntityName.ECRITURE, MakerCheckerStatus.PENDING)).thenReturn(List.of(demande));
        when(workflowService.findById(demande.getId(), MakerCheckerEntityName.ECRITURE)).thenReturn(MakerCheckerOutput.builder()
                .id(demande.getId()).entityName(MakerCheckerEntityName.ECRITURE).entityPk(id.toString())
                .maker(new UserRecordSmartOutput(auteur, "Auteur", "i", true)).status(MakerCheckerStatus.PENDING)
                .payload(Map.of("id", id.toString())).createdAt(Instant.now()).build());
        connecte(UUID.randomUUID());
    }

    private LigneEcritureEntity ligne(String compte, String debit, String credit) {
        return LigneEcritureEntity.builder().id(UUID.randomUUID()).compteCode(compte)
                .debit(new BigDecimal(debit)).credit(new BigDecimal(credit)).build();
    }

    private void connecte(UUID qui) {
        UserData donnees = new UserData("u", "U", qui.toString(), Set.of(), "u@sodepa.cm", Set.of(), "s", "j",
                UUID.randomUUID().toString(), Set.of());
        when(utilsService.getCurrentUser()).thenReturn(new CurrentUserAuthenticationToken("u", null, donnees));
    }

    private void refusee(String code) {
        assertEquals(code, assertThrows(ConflitMetierException.class, () -> adapter.validerEcriture(id)).getCode());
        assertEquals(StatutEcriture.SOUMIS, ecriture.getStatut());
        verifyNoInteractions(evenements);
        verify(workflowService, never()).update(any(), any(), any(), any());
    }

    @Test
    @DisplayName("l'auteur ne valide ni ne rejette sa propre écriture")
    void auteurRefuse() {
        connecte(auteur);
        refusee("VALIDATEUR_EST_AUTEUR");
        assertThrows(ConflitMetierException.class, () -> adapter.rejeterEcriture(id));
    }

    @Test
    @DisplayName("un circuit en cours : la décision se prend dans la boîte de réception")
    void circuitEnCours() {
        demande.setWorkflowInstanceId(UUID.randomUUID());
        when(etats.findActiveInstanceForEntity(any(), eq(id))).thenReturn(Optional.of(new WorkflowInstanceEntity()));
        refusee("DECISION_PAR_LE_CIRCUIT");
        assertThrows(ConflitMetierException.class, () -> adapter.rejeterEcriture(id));
    }

    @Test
    @DisplayName("une écriture jamais soumise ne se valide pas")
    void sansDemande() {
        when(demandes.findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(any(), any(), any())).thenReturn(List.of());
        refusee("ECRITURE_NON_SOUMISE");
    }

    @Test
    @DisplayName("un compte supprimé ou une période close depuis la saisie bloquent la validation")
    void controlesRejoues() {
        when(comptes.existsByCode("401100")).thenReturn(false);
        refusee("COMPTE_INCONNU");

        when(comptes.existsByCode("401100")).thenReturn(true);
        PeriodeComptableRepository periodes = mock(PeriodeComptableRepository.class);
        PeriodeComptableEntity close = mock(PeriodeComptableEntity.class);
        when(close.getStatut()).thenReturn("CLOTUREE");
        when(periodes.findByCodePeriode("2026-03")).thenReturn(Optional.of(close));
        ReflectionTestUtils.setField(adapter, "periodeComptableRepository", periodes);
        assertThrows(IllegalStateException.class, () -> adapter.validerEcriture(id));
        assertEquals(StatutEcriture.SOUMIS, ecriture.getStatut());
    }

    @Test
    @DisplayName("sans circuit, une autre personne valide, et la demande est close")
    void autrePersonneValide() {
        adapter.validerEcriture(id);
        assertEquals(StatutEcriture.VALIDE, ecriture.getStatut());
        verify(workflowService).update(eq(demande.getId()), eq(MakerCheckerStatus.ACCEPTED), any(), any());
    }

    @Test
    @DisplayName("une écriture déjà validée ne l'est pas une seconde fois")
    void dejaTranchee() {
        ecriture.setStatut(StatutEcriture.VALIDE);
        assertEquals("ECRITURE_DEJA_TRANCHEE",
                assertThrows(ConflitMetierException.class, () -> adapter.validerEcriture(id)).getCode());
    }

    @Test
    @DisplayName("soumettre un brouillon enregistre une demande, donc son auteur")
    void soumissionTracee() {
        ecriture.setStatut(StatutEcriture.BROUILLON);
        adapter.soumettrePourValidation(id);
        verify(workflowService).submitChange(eq(MakerCheckerEntityName.ECRITURE), eq(id.toString()), any(),
                eq(MakerCheckerOperationType.UPDATE));
    }
}
