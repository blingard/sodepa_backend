package com.sodepa.erp.formation;

import com.sodepa.erp.formation.application.FormationService;
import com.sodepa.erp.formation.infrastructure.entities.FormationPlanEntity;
import com.sodepa.erp.formation.infrastructure.entities.StatutPlanFormation;
import com.sodepa.erp.formation.infrastructure.repo.FormationPlanRepository;
import com.sodepa.erp.formation.presentation.responses.FormationPlanResponse;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Le plan de formation reçoit trois visas, SDRH, DAF puis DG, de trois
 * personnes distinctes. Avant le lot 2, un circuit de workflow les apposait
 * tous les trois sous l'identité de son dernier valideur, et rien n'en
 * vérifiait l'ordre.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FormationPlanVisasTest {

    @Mock private FormationPlanRepository plans;
    @Mock private UtilsService utilsService;

    @InjectMocks private FormationService service;

    private final UUID sdrh = UUID.randomUUID();
    private final UUID daf = UUID.randomUUID();
    private final UUID dg = UUID.randomUUID();
    private FormationPlanEntity plan;

    @BeforeEach
    void preparer() {
        ReflectionTestUtils.setField(service, "utilsService", utilsService);
        plan = FormationPlanEntity.builder().id(UUID.randomUUID()).anneeExercice(2027).intitule("Plan 2027")
                .statut(StatutPlanFormation.BROUILLON).build();
        when(plans.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(plans.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private void connecte(UUID utilisateur) {
        when(utilsService.getCurrentUserIdOrNull()).thenReturn(utilisateur);
    }

    @Test
    @DisplayName("trois personnes, dans l'ordre : le plan est approuvé et chaque visa retient son auteur")
    void parcoursNominal() {
        connecte(sdrh);
        service.viserSdrh(plan.getId());
        connecte(daf);
        service.viserDaf(plan.getId());
        connecte(dg);
        FormationPlanResponse approuve = service.approuverDg(plan.getId());

        assertEquals(StatutPlanFormation.VALIDE_DG, approuve.getStatut());
        assertTrue(approuve.isApprobationDg());
        assertEquals(sdrh, approuve.getVisaSdrhPar());
        assertEquals(daf, approuve.getVisaDafPar());
        assertEquals(dg, approuve.getApprobationDgPar());
        assertNotNull(approuve.getDateApprobationDg());
    }

    @Test
    @DisplayName("le DAF ne vise pas avant le SDRH, le DG n'approuve pas avant le DAF")
    void ordreImpose() {
        connecte(daf);
        assertEquals("VISA_PRECEDENT_MANQUANT",
                assertThrows(ConflitMetierException.class, () -> service.viserDaf(plan.getId())).getCode());
        connecte(dg);
        assertEquals("VISA_PRECEDENT_MANQUANT",
                assertThrows(ConflitMetierException.class, () -> service.approuverDg(plan.getId())).getCode());
        assertFalse(plan.isVisaDaf());
        assertFalse(plan.isApprobationDg());
    }

    @Test
    @DisplayName("une même personne n'appose pas deux visas")
    void personnesDistinctes() {
        connecte(sdrh);
        service.viserSdrh(plan.getId());
        assertEquals("VISAS_MEME_PERSONNE",
                assertThrows(ConflitMetierException.class, () -> service.viserDaf(plan.getId())).getCode());

        connecte(daf);
        service.viserDaf(plan.getId());
        assertEquals("VISAS_MEME_PERSONNE",
                assertThrows(ConflitMetierException.class, () -> service.approuverDg(plan.getId())).getCode());
        connecte(sdrh);
        assertEquals("VISAS_MEME_PERSONNE",
                assertThrows(ConflitMetierException.class, () -> service.approuverDg(plan.getId())).getCode());
        assertFalse(plan.isApprobationDg());
    }

    @Test
    @DisplayName("un visa déjà apposé ne se rappose pas")
    void visaUnique() {
        connecte(sdrh);
        service.viserSdrh(plan.getId());
        assertEquals("VISA_DEJA_APPOSE",
                assertThrows(ConflitMetierException.class, () -> service.viserSdrh(plan.getId())).getCode());
    }

    @Test
    @DisplayName("un circuit n'appose que le visa qui manque : il en faut trois, de trois valideurs, pour approuver")
    void visaSuivant() {
        connecte(sdrh);
        FormationPlanResponse apres1 = service.apposerVisaSuivant(plan.getId());
        assertTrue(apres1.isVisaSdrh());
        assertFalse(apres1.isVisaDaf());
        assertEquals(StatutPlanFormation.SOUMIS_DAF, apres1.getStatut());

        assertThrows(ConflitMetierException.class, () -> service.apposerVisaSuivant(plan.getId()),
                "le même valideur ne passe pas au visa suivant");

        connecte(daf);
        assertTrue(service.apposerVisaSuivant(plan.getId()).isVisaDaf());
        connecte(dg);
        assertEquals(StatutPlanFormation.VALIDE_DG, service.apposerVisaSuivant(plan.getId()).getStatut());

        connecte(UUID.randomUUID());
        assertEquals("VISA_DEJA_APPOSE",
                assertThrows(ConflitMetierException.class, () -> service.apposerVisaSuivant(plan.getId())).getCode());
    }
}
