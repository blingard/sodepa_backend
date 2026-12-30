package com.sodepa.erp.achats;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.achats.application.AchatsSecurityService;
import com.sodepa.erp.achats.application.AchatsService;
import com.sodepa.erp.achats.infrastructure.adapter.regles.RegleCreationExpressionBesoin;
import com.sodepa.erp.achats.infrastructure.adapter.regles.RegleCreationFournisseur;
import com.sodepa.erp.achats.infrastructure.adapter.regles.RegleCreationMarcheDossier;
import com.sodepa.erp.achats.infrastructure.adapter.regles.RegleCreationPvReception;
import com.sodepa.erp.achats.infrastructure.entities.FournisseurEntity;
import com.sodepa.erp.achats.infrastructure.repo.ExpressionBesoinRepository;
import com.sodepa.erp.achats.infrastructure.repo.FournisseurRepository;
import com.sodepa.erp.achats.infrastructure.repo.MarcheDossierRepository;
import com.sodepa.erp.achats.infrastructure.repo.MarcheReceptionPvRepository;
import com.sodepa.erp.achats.presentation.requests.CreerFournisseurRequest;
import com.sodepa.erp.achats.presentation.requests.CreerMarcheDossierRequest;
import com.sodepa.erp.comptabilite.generale.application.inputs.ValidateOrRejectSubmissionInput;
import com.sodepa.erp.share.MinioService;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.share.MakerCheckerOutput;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constat;
import com.sodepa.erp.share.doublons.CreationContesteeException;
import com.sodepa.erp.share.doublons.SignalementDoublon;
import com.sodepa.erp.share.doublons.VerificationCreation;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.application.WorkflowService;
import com.sodepa.erp.workflow.application.creation.ControleCreation;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowOperationEnAttenteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import java.lang.reflect.Constructor;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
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
 * Doublons et codes des achats (lot 4) : fournisseur, dossier de marché,
 * procès-verbal de réception. Une ressemblance demande un motif (409 sans
 * lui), le motif part avec la demande ; une référence absente est refusée
 * sous son champ (400) ; la vérification n'écrit rien ; le code est attribué
 * à la création réelle ; le fichier d'un PV rejeté ou expiré quitte MinIO.
 */
public class DoublonsAchatsTest {

    private final FournisseurRepository fournisseurs = mock(FournisseurRepository.class);
    private final ExpressionBesoinRepository besoins = mock(ExpressionBesoinRepository.class);
    private final MarcheDossierRepository dossiers = mock(MarcheDossierRepository.class);
    private final MarcheReceptionPvRepository pvs = mock(MarcheReceptionPvRepository.class);
    private final AchatsSecurityService securite = mock(AchatsSecurityService.class);
    private final WorkflowService workflow = mock(WorkflowService.class);
    private final MinioService minio = mock(MinioService.class);
    private final UtilsService utils = mock(UtilsService.class);
    private final com.sodepa.erp.budgetaire.ligne.application.LignesImputables lignesImputables =
            mock(com.sodepa.erp.budgetaire.ligne.application.LignesImputables.class);

    private AchatsService service;

    @BeforeEach
    void preparer() {
        ControleCreation controle = new ControleCreation(mock(MakerCheckerRequestJpaRepo.class),
                mock(WorkflowOperationEnAttenteRepository.class));
        service = construire(AchatsService.class, securite, fournisseurs, besoins, dossiers, pvs, workflow, minio,
                Clock.systemDefaultZone(), new ObjectMapper().findAndRegisterModules(), controle,
                new RegleCreationFournisseur(fournisseurs),
                new RegleCreationExpressionBesoin(besoins, mock(UniteOrganisationnelleRepository.class), mock(EmployeRepository.class),
                        lignesImputables),
                new RegleCreationMarcheDossier(dossiers, fournisseurs, besoins, lignesImputables),
                new RegleCreationPvReception(pvs, dossiers));
        when(workflow.submitChange(any(), anyString(), anyMap(), any(), any(), any())).thenReturn(UUID.randomUUID());
        when(securite.getUtilsService()).thenReturn(utils);
        when(utils.getCurrentUserData()).thenReturn(new UserData("checker", "Checker", UUID.randomUUID().toString(),
                Set.of(), null, Set.of(), "s", "j", UUID.randomUUID().toString(), Set.of()));
    }

    @Test
    @DisplayName("FOURNISSEUR : même raison sociale — doublon probable, 409 sans motif ; motif transmis, aucun code soumis")
    void fournisseurDoublonProbable() {
        when(fournisseurs.memeFournisseur(CleMetier.normaliser("Provende SA"), CleMetier.normaliser("M0123")))
                .thenReturn(List.<Object[]>of(new Object[]{UUID.randomUUID().toString(), "FRN-2026-0004 — PROVENDE S.A."}));

        CreationContesteeException refus = assertThrows(CreationContesteeException.class,
                () -> service.creerFournisseur(fournisseur("Provende  sa", null)));
        assertEquals(HttpStatus.CONFLICT, refus.getStatus());
        assertEquals(Constat.DOUBLON_PROBABLE, refus.getCode());
        assertEquals("raisonSociale", refus.getVerification().constats().getFirst().champ());
        verify(workflow, never()).submitChange(any(), anyString(), anyMap(), any(), any(), any());

        service.creerFournisseur(fournisseur("Provende SA", "Filiale distincte, autre contribuable"));
        verify(workflow).submitChange(eq(MakerCheckerEntityName.FOURNISSEUR), anyString(),
                argThat(charge -> !charge.containsKey("code") && !charge.containsKey("motifDoublon")),
                eq(MakerCheckerOperationType.CREATE), isNull(),
                argThat((SignalementDoublon d) -> d != null && "Filiale distincte, autre contribuable".equals(d.motif())
                        && d.ressemblances().size() == 1));
    }

    @Test
    @DisplayName("FOURNISSEUR : code FRN-AAAA-NNNN attribué à la création réelle")
    void fournisseurCodeALaCreation() {
        when(fournisseurs.findByCode(anyString())).thenReturn(Optional.empty());
        when(fournisseurs.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.creerFournisseurDepuisCircuit(fournisseur("Agro Nord", null));

        ArgumentCaptor<FournisseurEntity> cree = ArgumentCaptor.forClass(FournisseurEntity.class);
        verify(fournisseurs).save(cree.capture());
        assertTrue(cree.getValue().getCode().matches("FRN-" + LocalDate.now().getYear() + "-\\d{4,}"), cree.getValue().getCode());
    }

    @Test
    @DisplayName("MARCHE_DOSSIER : fournisseur introuvable refusé sous fournisseurId (400) ; la vérification n'écrit rien")
    void dossierFournisseurIntrouvable() {
        UUID inconnu = UUID.randomUUID();
        CreerMarcheDossierRequest requete = CreerMarcheDossierRequest.builder().objet("Tourteau").fournisseurId(inconnu).build();

        CreationContesteeException refus = assertThrows(CreationContesteeException.class, () -> service.creerDossier(requete));
        assertEquals(HttpStatus.BAD_REQUEST, refus.getStatus());
        assertEquals("FOURNISSEUR_INTROUVABLE", refus.getCode());

        VerificationCreation verification = service.verifierCreationDossier(requete);
        assertEquals(List.of("fournisseurId"), verification.constats().stream().map(Constat::champ).toList());
        verify(securite, times(2)).checkPermission(Permissions.CREATE_FOLDER);
        verify(dossiers, never()).save(any());
        verify(workflow, never()).submitChange(any(), anyString(), anyMap(), any(), any(), any());
    }

    @Test
    @DisplayName("MARCHE_RECEPTION_PV : le fichier d'une demande rejetée, ou expirée, est retiré de MinIO")
    void pvRejeteOuExpireRetireLeFichier() throws Exception {
        UUID rejete = UUID.randomUUID();
        when(workflow.findById(rejete, MakerCheckerEntityName.MARCHE_RECEPTION_PV)).thenReturn(demandePv(rejete, "rejet"));
        service.validateOrRejectPvReception(new ValidateOrRejectSubmissionInput(rejete, MakerCheckerStatus.REJECTED, "non conforme",
                MakerCheckerOperationType.CREATE));
        verify(minio).deleteFile("achats/receptions/rejet/pv_reception_1.pdf");

        UUID expire = UUID.randomUUID();
        when(workflow.findById(expire, MakerCheckerEntityName.MARCHE_RECEPTION_PV)).thenReturn(demandePv(expire, "expire"));
        doThrow(new ConflitMetierException("DEMANDE_EXPIREE", "expirée")).when(workflow).validate(eq(expire), any(), any());
        assertThrows(ConflitMetierException.class, () -> service.validateOrRejectPvReception(
                new ValidateOrRejectSubmissionInput(expire, MakerCheckerStatus.ACCEPTED, null, MakerCheckerOperationType.CREATE)));
        verify(minio).deleteFile("achats/receptions/expire/pv_reception_1.pdf");
    }

    private static MakerCheckerOutput demandePv(UUID id, String dossier) {
        return MakerCheckerOutput.builder().id(id).entityName(MakerCheckerEntityName.MARCHE_RECEPTION_PV)
                .entityPk(UUID.randomUUID().toString()).status(MakerCheckerStatus.PENDING)
                .payload(Map.of("fichierUrl", "http://minio:9000/sodepa/achats/receptions/" + dossier + "/pv_reception_1.pdf",
                        "montantFactureLiquide", BigDecimal.ONE))
                .createdAt(Instant.now()).expiredAt(Instant.now().plus(1, ChronoUnit.DAYS))
                .checkerOperationType(MakerCheckerOperationType.CREATE).build();
    }

    private static CreerFournisseurRequest fournisseur(String raisonSociale, String motif) {
        return CreerFournisseurRequest.builder().raisonSociale(raisonSociale).numeroContribuable("M0123")
                .motifDoublon(motif).build();
    }

    /** Service réel : les dépendances fournies à leur place, les autres simulées. */
    @SuppressWarnings("unchecked")
    public static <T> T construire(Class<T> classe, Object... fournis) {
        Constructor<?> constructeur = classe.getDeclaredConstructors()[0];
        constructeur.setAccessible(true);
        List<Object> arguments = new ArrayList<>();
        for (Class<?> type : constructeur.getParameterTypes()) {
            Object fourni = null;
            for (Object f : fournis) {
                if (type.isInstance(f)) {
                    fourni = f;
                }
            }
            arguments.add(fourni != null ? fourni : mock(type));
        }
        try {
            return (T) constructeur.newInstance(arguments.toArray());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(classe.getSimpleName(), e);
        }
    }
}
