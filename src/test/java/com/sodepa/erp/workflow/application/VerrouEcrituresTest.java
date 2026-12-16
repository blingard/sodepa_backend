package com.sodepa.erp.workflow.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sodepa.erp.comptabilite.generale.infrastructure.entities.EcritureEntity;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

class VerrouEcrituresTest {

    private VerrouEcritures verrou;

    @BeforeEach
    void preparer() {
        verrou = new VerrouEcritures(null);
        ReflectionTestUtils.setField(verrou, "mode", "bloquer");
        ReflectionTestUtils.setField(verrou, "autorisesEnPlus", List.of("com.sodepa.erp.rh."));
        RequestContextHolder.setRequestAttributes(
                new ServletRequestAttributes(new MockHttpServletRequest("POST", "/api/ecritures")));
    }

    @AfterEach
    void nettoyer() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void permis() {
        assertThat(verrou.permis(MakerCheckerRequestEntity.class.getName())).isTrue();
        assertThat(verrou.permis("com.sodepa.erp.workflow.infrastructure.entities.WorkflowTacheEntity")).isTrue();
        assertThat(verrou.permis("com.sodepa.erp.securite.SessionUtilisateurEntity")).isTrue();
        assertThat(verrou.permis("com.sodepa.erp.rh.EmployeEntity")).isTrue();
        assertThat(verrou.permis("com.sodepa.erp.discussions.infrastructure.MessageEntity")).isTrue();
        assertThat(verrou.permis(EcritureEntity.class.getName())).isFalse();
    }

    @Test
    void bloqueHorsCircuit() {
        assertThatThrownBy(() -> verrou.controler(new EcritureEntity(), "création"))
                .isInstanceOf(ConflitMetierException.class);
    }

    @Test
    void laisseLeMoteur() {
        assertThatCode(() -> DecisionDuMoteur.pendant(() -> verrou.controler(new EcritureEntity(), "création")))
                .doesNotThrowAnyException();
    }

    @Test
    void laisseHorsRequete() {
        RequestContextHolder.resetRequestAttributes();
        assertThatCode(() -> verrou.controler(new EcritureEntity(), "création")).doesNotThrowAnyException();
    }

    @Test
    void signaleSansBloquer() {
        ReflectionTestUtils.setField(verrou, "mode", "signaler");
        assertThatCode(() -> verrou.controler(new EcritureEntity(), "création")).doesNotThrowAnyException();
    }
}
