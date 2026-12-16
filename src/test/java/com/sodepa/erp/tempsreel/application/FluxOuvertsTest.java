package com.sodepa.erp.tempsreel.application;

import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.tempsreel.presentation.TempsReelRestController;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class FluxOuvertsTest {

    private final List<Object> evenements = new CopyOnWriteArrayList<>();
    private final FluxOuverts flux = new FluxOuverts(evenements::add);
    private final UtilsService utilsService = mock(UtilsService.class);
    private final JwtDecoder jetons = mock(JwtDecoder.class);
    private final UUID awa = UUID.randomUUID();
    private final UUID paul = UUID.randomUUID();
    private MockMvc mvc;

    @BeforeEach
    void preparer() {
        mvc = MockMvcBuilders.standaloneSetup(new TempsReelRestController(flux, utilsService, jetons)).build();
        when(jetons.decode(any())).thenReturn(Jwt.withTokenValue("jeton").header("alg", "none").claim("sub", "x")
                .expiresAt(Instant.now().plusSeconds(300)).build());
    }

    @AfterEach
    void arreter() {
        flux.stop();
    }

    @Test
    @DisplayName("chaque compte reçoit ses signaux, et seulement les siens")
    void chacunSesSignaux() throws Exception {
        MvcResult fluxAwa = suivre(awa);
        MvcResult fluxPaul = suivre(paul);
        assertThat(evenements).containsExactly(new ConnexionTempsReel(awa, true), new ConnexionTempsReel(paul, true));

        flux.prevenir(Sujet.NOTIFICATIONS, Set.of(awa));
        flux.prevenir(Sujet.TACHES, Set.of());

        attendre(fluxAwa, "data:NOTIFICATIONS");
        attendre(fluxAwa, "data:TACHES");
        attendre(fluxPaul, "data:TACHES");
        assertThat(contenu(fluxPaul)).doesNotContain("NOTIFICATIONS");
    }

    @Test
    @DisplayName("au-delà de cinq flux, le plus ancien du compte se ferme ; le départ ne s'annonce qu'au dernier")
    void plafondEtDepart() throws Exception {
        MvcResult premier = suivre(awa);
        for (int i = 0; i < FluxOuverts.FLUX_PAR_COMPTE; i++) {
            suivre(awa);
        }
        assertThat(premier.getAsyncResult(2000)).isNull();
        assertThat(flux.comptesConnectes()).containsExactly(awa);
        assertThat(evenements).containsExactly(new ConnexionTempsReel(awa, true));
    }

    private MvcResult suivre(UUID compte) throws Exception {
        when(utilsService.getCurrentUserData()).thenReturn(UserData.builder().userId(compte.toString())
                .username("u").jwtToken("jeton").build());
        MvcResult resultat = mvc.perform(get("/api/v1/temps-reel/flux").accept("text/event-stream"))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted())
                .andExpect(header().string("X-Accel-Buffering", "no"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store, no-transform"))
                .andReturn();
        attendre(resultat, ":ok");
        return resultat;
    }

    private static String contenu(MvcResult resultat) throws Exception {
        return resultat.getResponse().getContentAsString();
    }

    private static void attendre(MvcResult resultat, String texte) {
        assertTimeoutPreemptively(java.time.Duration.ofSeconds(5), () -> {
            while (!contenu(resultat).contains(texte)) {
                Thread.sleep(20);
            }
        });
    }
}
