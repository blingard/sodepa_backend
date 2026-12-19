package com.sodepa.erp.share.erreurs;

import com.sodepa.erp.fiscalite.infrastructure.entities.RegimeFiscalEntity;
import com.sodepa.erp.formation.presentation.requests.InscrireEmployeFormationRequest;
import com.sodepa.erp.notification.presentation.dto.UpsertNotificationRuleRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Corps JSON incomplet ou mal typé : le champ fautif revient sous
 * {@code details.constats}, comme un refus de création, au lieu d'un 400
 * générique. Lecture par le convertisseur JSON de Spring (Jackson 3).
 */
class CorpsJsonIncompletTest {

    /** Points d'entrée d'essai qui reçoivent les formulaires réels. */
    @RestController
    static class Essais {

        record Ligne(BigDecimal montant, int quantite, LocalDate date) {
        }

        record Piece(String libelle, List<Ligne> lignes) {
        }

        @PostMapping("/essai/regle")
        void regle(@RequestBody UpsertNotificationRuleRequest corps) {
        }

        @PostMapping("/essai/regime")
        void regime(@RequestBody RegimeFiscalEntity corps) {
        }

        @PostMapping("/essai/inscription")
        void inscription(@RequestBody InscrireEmployeFormationRequest corps) {
        }

        @PostMapping("/essai/piece")
        void piece(@RequestBody Piece corps) {
        }
    }

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new Essais())
            .setControllerAdvice(new GestionnaireErreursApi())
            .build();

    private ResultActions envoyer(String route, String json) throws Exception {
        return mvc.perform(post(route).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    @DisplayName("oui/non absent d'un record (règle de notification) : 400 CHAMP_OBLIGATOIRE sous « actif »")
    void primitifAbsentDUnRecord() throws Exception {
        envoyer("/essai/regle", "{\"typeEvenement\":\"X\",\"canal\":\"EMAIL\",\"critique\":false}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CHAMP_OBLIGATOIRE"))
                .andExpect(jsonPath("$.message").value(containsString("« actif »")))
                .andExpect(jsonPath("$.details.constats", hasSize(1)))
                .andExpect(jsonPath("$.details.constats[0].champ").value("actif"))
                .andExpect(jsonPath("$.details.constats[0].code").value("CHAMP_OBLIGATOIRE"))
                .andExpect(jsonPath("$.details.constats[0].bloquant").value(true))
                .andExpect(jsonPath("$.details.constats[0].ressemblances", hasSize(0)))
                .andExpect(jsonPath("$.details.constats[0].message").value(containsString("oui ou non")));
    }

    @Test
    @DisplayName("oui/non envoyé à null (régime fiscal, inscription à une formation) : CHAMP_OBLIGATOIRE sous le champ")
    void primitifNul() throws Exception {
        envoyer("/essai/regime", "{\"code\":\"RSI\",\"assujettiTva\":null}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CHAMP_OBLIGATOIRE"))
                .andExpect(jsonPath("$.details.constats[0].champ").value("assujettiTva"));
        envoyer("/essai/inscription", "{\"attestationDelivree\":null}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.constats[0].champ").value("attestationDelivree"))
                .andExpect(jsonPath("$.details.constats[0].code").value("CHAMP_OBLIGATOIRE"));
    }

    @Test
    @DisplayName("mauvais type : CHAMP_TYPE_INVALIDE, chemin à points et index entre crochets")
    void mauvaisType() throws Exception {
        envoyer("/essai/piece", "{\"libelle\":\"P\",\"lignes\":[{\"montant\":1,\"quantite\":1},"
                + "{\"montant\":\"abc\",\"quantite\":2}]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CHAMP_TYPE_INVALIDE"))
                .andExpect(jsonPath("$.details.constats[0].champ").value("lignes[1].montant"))
                .andExpect(jsonPath("$.details.constats[0].message")
                        .value("Valeur non conforme pour « lignes[1].montant » : nombre attendu."));
        envoyer("/essai/piece", "{\"lignes\":[{\"montant\":1,\"quantite\":1,\"date\":\"2026-13-45\"}]}")
                .andExpect(jsonPath("$.details.constats[0].champ").value("lignes[0].date"))
                .andExpect(jsonPath("$.details.constats[0].message").value(containsString("AAAA-MM-JJ")));
        envoyer("/essai/regle", "{\"typeEvenement\":\"X\",\"canal\":\"PIGEON\",\"actif\":true,\"critique\":false}")
                .andExpect(jsonPath("$.code").value("CHAMP_TYPE_INVALIDE"))
                .andExpect(jsonPath("$.details.constats[0].champ").value("canal"))
                .andExpect(jsonPath("$.details.constats[0].message").value(containsString("EMAIL")));
    }

    @Test
    @DisplayName("primitif absent dans un élément de liste : CHAMP_OBLIGATOIRE sous lignes[0].quantite")
    void primitifAbsentDansUneListe() throws Exception {
        envoyer("/essai/piece", "{\"lignes\":[{\"montant\":1}]}")
                .andExpect(jsonPath("$.code").value("CHAMP_OBLIGATOIRE"))
                .andExpect(jsonPath("$.details.constats[0].champ").value("lignes[0].quantite"));
    }

    @Test
    @DisplayName("JSON illisible, sans champ désigné : 400 REQUETE_INVALIDE générique, sans constats")
    void jsonIllisible() throws Exception {
        envoyer("/essai/piece", "{\"libelle\":")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REQUETE_INVALIDE"))
                .andExpect(jsonPath("$.details").doesNotExist());
    }

    @Test
    @DisplayName("erreur Jackson 2 avec chemin : même constat")
    void jackson2() {
        com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                .registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule())
                .enable(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES);
        Exception erreur = org.junit.jupiter.api.Assertions.assertThrows(Exception.class,
                () -> mapper.readValue("{\"lignes\":[{\"montant\":1,\"quantite\":null}]}", Essais.Piece.class));
        HttpMessageNotReadableException ex = new HttpMessageNotReadableException("illisible", erreur,
                new MockHttpInputMessage(new byte[0]));

        ResponseEntity<Map<String, Object>> reponse = new GestionnaireErreursApi()
                .traiterJsonIllisible(ex, new MockHttpServletRequest("POST", "/essai"));

        assertThat(reponse.getBody()).containsEntry("code", "CHAMP_OBLIGATOIRE");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> constats = (List<Map<String, Object>>)
                ((Map<String, Object>) reponse.getBody().get("details")).get("constats");
        assertThat(constats).singleElement().satisfies(c -> assertThat(c)
                .containsEntry("champ", "lignes[0].quantite").containsEntry("bloquant", true));
    }
}
