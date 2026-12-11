package com.sodepa.erp.authentication;

import com.sodepa.erp.authentication.application.inputs.ChangePasswordInput;
import com.sodepa.erp.authentication.application.usecase.ChangePasswordUseCase;
import com.sodepa.erp.authentication.application.usecase.DeleteSessionUseCase;
import com.sodepa.erp.authentication.application.usecase.ListSessionsUseCase;
import com.sodepa.erp.authentication.application.usecase.LoginUseCase;
import com.sodepa.erp.authentication.application.usecase.LogoutUseCase;
import com.sodepa.erp.authentication.application.usecase.PremierMotDePasseUseCase;
import com.sodepa.erp.authentication.application.usecase.RefreshTokenUseCase;
import com.sodepa.erp.authentication.presentation.rest.AuthenticationRestController;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.GestionnaireErreursApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Changement de mot de passe d'un utilisateur connecté (#223, point 2) : un mot
 * de passe faible doit rendre 400 avec la règle enfreinte, que le front affiche
 * sous le champ, et non une erreur interne opaque.
 */
class ChangementMotDePasseValidationTest {

    private final ChangePasswordUseCase changePasswordUseCase = mock(ChangePasswordUseCase.class);
    private final UtilsService utilsService = mock(UtilsService.class);
    private MockMvc mvc;

    @BeforeEach
    void preparer() {
        LocalValidatorFactoryBean validateur = new LocalValidatorFactoryBean();
        validateur.afterPropertiesSet();
        AuthenticationRestController controleur = new AuthenticationRestController(
                mock(LoginUseCase.class), mock(RefreshTokenUseCase.class), mock(LogoutUseCase.class),
                mock(ListSessionsUseCase.class), mock(DeleteSessionUseCase.class), changePasswordUseCase,
                mock(PremierMotDePasseUseCase.class), utilsService);
        mvc = MockMvcBuilders.standaloneSetup(controleur)
                .setControllerAdvice(new GestionnaireErreursApi())
                .setValidator(validateur)
                .build();
    }

    @Test
    @DisplayName("Mot de passe faible : 400 VALIDATION, la règle enfreinte rattachée au champ password")
    void motDePasseFaibleRefuseEn400() throws Exception {
        mvc.perform(post("/api/auth/change-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"court\",\"currentPassword\":\"Ancien#2026x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION"))
                .andExpect(jsonPath("$.errors.password").value("PASSWORD_TOO_SHORT"));
        verify(changePasswordUseCase, never()).execute(any());
    }

    @Test
    @DisplayName("Mot de passe absent : 400, pas d'appel à Keycloak")
    void motDePasseAbsentRefuseEn400() throws Exception {
        mvc.perform(post("/api/auth/change-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"Ancien#2026x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").value("PASSWORD_INVALID_NULL_OR_EMPTY"));
        verify(changePasswordUseCase, never()).execute(any());
    }

    @Test
    @DisplayName("Mot de passe robuste : transmis au cas d'utilisation avec le compte connecté")
    void motDePasseRobusteTransmis() throws Exception {
        when(utilsService.getCurrentUserData()).thenReturn(new UserData("agent", "Agent", "id-metier", Set.of(),
                null, Set.of(), "session", "jeton", "iam-agent", Set.of()));
        mvc.perform(post("/api/auth/change-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\":\"Robuste#2026x\",\"currentPassword\":\"Ancien#2026x\"}"))
                .andExpect(status().isOk());
        ArgumentCaptor<ChangePasswordInput> saisie = ArgumentCaptor.forClass(ChangePasswordInput.class);
        verify(changePasswordUseCase).execute(saisie.capture());
        assertEquals("Robuste#2026x", saisie.getValue().newPassword());
        assertEquals("iam-agent", saisie.getValue().userId());
    }
}
