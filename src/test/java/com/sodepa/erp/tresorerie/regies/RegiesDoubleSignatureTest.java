package com.sodepa.erp.tresorerie.regies;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.audit.application.usecase.AuditEventPublisher;
import com.sodepa.erp.configuration.parametres.application.ParametreConfigurationService;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.tresorerie.regies.application.RegiesTresorerieService;
import com.sodepa.erp.tresorerie.regies.infrastructure.entities.StatutApprovisionnementRegie;
import com.sodepa.erp.tresorerie.regies.infrastructure.entities.TresorerieRegieApprovisionnementEntity;
import com.sodepa.erp.tresorerie.regies.infrastructure.entities.TresorerieRegieEntity;
import com.sodepa.erp.tresorerie.regies.infrastructure.repo.TresorerieRegieApprovisionnementRepository;
import com.sodepa.erp.tresorerie.regies.infrastructure.repo.TresorerieRegieDepenseRepository;
import com.sodepa.erp.tresorerie.regies.infrastructure.repo.TresorerieRegieRepository;
import com.sodepa.erp.tresorerie.regies.presentation.responses.TresorerieRegieApprovisionnementResponse;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.application.WorkflowService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Double signature DAF puis DG d'un approvisionnement de régie.
 * <p>
 * Avant ce correctif, les deux signatures exigeaient la même habilitation et
 * l'entité ne gardait pas leurs auteurs : un seul détenteur pouvait viser puis
 * débloquer les fonds. Ces tests fixent les deux garde-fous : une habilitation
 * propre à chaque signature, et deux signataires distincts.
 * </p>
 */
@ExtendWith(MockitoExtension.class)
class RegiesDoubleSignatureTest {

    private static final UUID DAF = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID DG = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID APPROV_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");

    @Mock private TresorerieRegieRepository regieRepository;
    @Mock private TresorerieRegieApprovisionnementRepository approvRepository;
    @Mock private TresorerieRegieDepenseRepository depenseRepository;
    @Mock private ParametreConfigurationService configService;
    @Mock private WorkflowService workflowService;
    @Mock private UtilsService utilsService;
    @Mock private AuditEventPublisher auditEventPublisher;

    private RegiesTresorerieService service;
    private TresorerieRegieEntity regie;

    @BeforeEach
    void preparer() {
        service = new RegiesTresorerieService(regieRepository, approvRepository, depenseRepository,
                configService, workflowService, utilsService, new ObjectMapper(), auditEventPublisher, null, null, null);
        regie = TresorerieRegieEntity.builder().id(UUID.randomUUID()).code("REGIE_NDOKAYO").nom("Régie du ranch de Ndokayo")
                .soldeActuelFcfa(new BigDecimal("150000")).build();
        lenient().when(approvRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private TresorerieRegieApprovisionnementEntity demande(StatutApprovisionnementRegie statut, UUID signataireDaf) {
        return TresorerieRegieApprovisionnementEntity.builder()
                .id(APPROV_ID).numeroDemande("APPROV-NDOKAYO-2026-0001").regie(regie)
                .montantDemandeFcfa(new BigDecimal("500000")).motifReapprovisionnement("Menues dépenses de décembre")
                .dateDemande(LocalDate.of(2026, 12, 1)).statut(statut)
                .signatureDaf(signataireDaf != null).signataireDafId(signataireDaf)
                .dateSignatureDaf(signataireDaf != null ? Instant.parse("2026-12-02T08:00:00Z") : null)
                .build();
    }

    private void enAttente(TresorerieRegieApprovisionnementEntity entity) {
        when(approvRepository.findById(APPROV_ID)).thenReturn(Optional.of(entity));
    }

    private void connecte(UUID userId) {
        when(utilsService.getCurrentUserData()).thenReturn(new UserData(
                "u", "Utilisateur", userId.toString(), Set.of(), "u@sodepa.cm", Set.of(), "s", "jwt", "iam",
                Set.of(), false));
    }

    private static String code(ApiException e) {
        return e.getCode();
    }

    @Nested
    @DisplayName("Visa DAF")
    class VisaDaf {

        @Test
        @DisplayName("exige SIGNER_DAF_APPROVISIONNEMENT et ne touche à rien sans elle")
        void exigeSaPropreHabilitation() {
            doThrow(new AccesRefuseException("refus")).when(utilsService).hasPermission(Permissions.SIGNER_DAF_APPROVISIONNEMENT);

            assertThrows(AccesRefuseException.class, () -> service.signerDaf(APPROV_ID));
            verify(approvRepository, never()).save(any());
        }

        @Test
        @DisplayName("enregistre le signataire et passe la demande en attente du DG")
        void enregistreLeSignataire() {
            TresorerieRegieApprovisionnementEntity entity = demande(StatutApprovisionnementRegie.EN_ATTENTE_DAF, null);
            enAttente(entity);
            connecte(DAF);

            TresorerieRegieApprovisionnementResponse reponse = service.signerDaf(APPROV_ID);

            verify(utilsService).hasPermission(Permissions.SIGNER_DAF_APPROVISIONNEMENT);
            assertEquals(StatutApprovisionnementRegie.EN_ATTENTE_DG, reponse.getStatut());
            assertTrue(reponse.isSignatureDaf());
            assertEquals(DAF, reponse.getSignataireDafId());
            assertNotNull(reponse.getDateSignatureDaf());
        }

        @Test
        @DisplayName("refuse en 409 une demande déjà visée")
        void refuseUnSecondVisa() {
            enAttente(demande(StatutApprovisionnementRegie.EN_ATTENTE_DG, DAF));

            ConflitMetierException e = assertThrows(ConflitMetierException.class, () -> service.signerDaf(APPROV_ID));
            assertEquals("APPROVISIONNEMENT_PAS_EN_ATTENTE_DAF", code(e));
            verify(approvRepository, never()).save(any());
        }

        @Test
        @DisplayName("répond 404 sur une demande inconnue")
        void demandeInconnue() {
            when(approvRepository.findById(APPROV_ID)).thenReturn(Optional.empty());

            assertThrows(RessourceIntrouvableException.class, () -> service.signerDaf(APPROV_ID));
        }
    }

    @Nested
    @DisplayName("Signature DG")
    class SignatureDg {

        @Test
        @DisplayName("exige SIGNER_DG_APPROVISIONNEMENT : le visa DAF ne suffit pas")
        void exigeSaPropreHabilitation() {
            doThrow(new AccesRefuseException("refus")).when(utilsService).hasPermission(Permissions.SIGNER_DG_APPROVISIONNEMENT);

            assertThrows(AccesRefuseException.class, () -> service.signerDgEtDebloquer(APPROV_ID, null));
            verify(approvRepository, never()).save(any());
            verify(regieRepository, never()).save(any());
        }

        @Test
        @DisplayName("refuse le signataire du visa DAF, sans créditer la caisse")
        void refuseLeMemeSignataire() {
            enAttente(demande(StatutApprovisionnementRegie.EN_ATTENTE_DG, DAF));
            connecte(DAF);

            ConflitMetierException e = assertThrows(ConflitMetierException.class,
                    () -> service.signerDgEtDebloquer(APPROV_ID, "VIR-001"));

            assertEquals("DOUBLE_SIGNATURE_MEME_PERSONNE", code(e));
            assertEquals(new BigDecimal("150000"), regie.getSoldeActuelFcfa());
            verify(approvRepository, never()).save(any());
            verify(regieRepository, never()).save(any());
        }

        @Test
        @DisplayName("débloque les fonds quand une autre personne signe")
        void debloqueAvecUnSecondSignataire() {
            TresorerieRegieApprovisionnementEntity entity = demande(StatutApprovisionnementRegie.EN_ATTENTE_DG, DAF);
            enAttente(entity);
            connecte(DG);

            TresorerieRegieApprovisionnementResponse reponse = service.signerDgEtDebloquer(APPROV_ID, "VIR-001");

            verify(utilsService).hasPermission(Permissions.SIGNER_DG_APPROVISIONNEMENT);
            assertEquals(StatutApprovisionnementRegie.APPROUVE_APPROVISIONNE, reponse.getStatut());
            assertEquals(DAF, reponse.getSignataireDafId());
            assertEquals(DG, reponse.getSignataireDgId());
            assertEquals("VIR-001", reponse.getReferenceVirementBanque());
            assertEquals(new BigDecimal("650000"), regie.getSoldeActuelFcfa());
            verify(regieRepository).save(regie);
        }

        @Test
        @DisplayName("refuse en 409 tant que le DAF n'a pas visé")
        void exigeLeVisaDaf() {
            enAttente(demande(StatutApprovisionnementRegie.EN_ATTENTE_DAF, null));

            ConflitMetierException e = assertThrows(ConflitMetierException.class,
                    () -> service.signerDgEtDebloquer(APPROV_ID, null));
            assertEquals("VISA_DAF_REQUIS", code(e));
            verify(regieRepository, never()).save(any());
        }

        @Test
        @DisplayName("refuse en 409 une demande déjà débloquée")
        void refuseUnSecondDeblocage() {
            TresorerieRegieApprovisionnementEntity entity = demande(StatutApprovisionnementRegie.APPROUVE_APPROVISIONNE, DAF);
            entity.setSignatureDg(true);
            entity.setSignataireDgId(DG);
            enAttente(entity);

            ConflitMetierException e = assertThrows(ConflitMetierException.class,
                    () -> service.signerDgEtDebloquer(APPROV_ID, null));
            assertEquals("APPROVISIONNEMENT_DEJA_DEBLOQUE", code(e));
            assertEquals(new BigDecimal("150000"), regie.getSoldeActuelFcfa());
            verify(regieRepository, never()).save(any());
        }
    }
}
