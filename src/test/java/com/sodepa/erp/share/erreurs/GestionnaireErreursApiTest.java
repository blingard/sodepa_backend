package com.sodepa.erp.share.erreurs;

import org.apache.tomcat.util.http.fileupload.impl.SizeLimitExceededException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Forme des réponses d'erreur applicatives. */
class GestionnaireErreursApiTest {

    private final GestionnaireErreursApi gestionnaire = new GestionnaireErreursApi();
    private final MockHttpServletRequest requete = new MockHttpServletRequest("POST", "/api/achats/demandes/1/viser");

    @Test
    @DisplayName("Un refus métier qui porte des valeurs les rend sous « details » (disponible restant d'une ligne)")
    void detailsRendus() {
        UUID ligne = UUID.randomUUID();

        ResponseEntity<Map<String, Object>> reponse = gestionnaire.traiterApi(new ConflitMetierException(
                "CREDIT_INSUFFISANT", "Crédit insuffisant.", Map.of("ligneId", ligne, "disponible", 400_000L)), requete);

        assertThat(reponse.getStatusCode().value()).isEqualTo(409);
        assertThat(reponse.getBody())
                .containsEntry("code", "CREDIT_INSUFFISANT")
                .containsEntry("path", "/api/achats/demandes/1/viser")
                .containsEntry("details", Map.of("ligneId", ligne, "disponible", 400_000L));
    }

    @Test
    @DisplayName("Sans valeurs, la réponse garde sa forme habituelle, sans « details »")
    void sansDetails() {
        ResponseEntity<Map<String, Object>> reponse = gestionnaire.traiterApi(
                new ConflitMetierException("EXERCICE_EXISTANT", "L'exercice 2027 existe déjà."), requete);

        assertThat(reponse.getBody()).doesNotContainKey("details").doesNotContainKey("errors");
    }

    @Test
    @DisplayName("Un nom de fichier trop long se dit, il ne passe pas pour un fichier trop lourd (#278)")
    void nomDeFichierTropLong() {
        MaxUploadSizeExceededException enTete = new MaxUploadSizeExceededException(-1, new IllegalStateException(
                new SizeLimitExceededException("Header section has more than 4096 bytes (maybe it is not properly terminated)", 4096, 4096)));

        ResponseEntity<Map<String, Object>> nom = gestionnaire.traiterFichierTropVolumineux(enTete, requete);
        assertThat(nom.getStatusCode().value()).isEqualTo(400);
        assertThat(nom.getBody()).containsEntry("code", "NOM_FICHIER_TROP_LONG");

        ResponseEntity<Map<String, Object>> poids = gestionnaire.traiterFichierTropVolumineux(
                new MaxUploadSizeExceededException(10_000_000L), requete);
        assertThat(poids.getBody().get("code")).isNotEqualTo("NOM_FICHIER_TROP_LONG");
    }

    @Test
    @DisplayName("Une route inconnue rend 404, pas une erreur interne")
    void routeInconnue() {
        ResponseEntity<Map<String, Object>> reponse = gestionnaire.traiterRouteInconnue(
                new NoResourceFoundException(org.springframework.http.HttpMethod.GET, "/api/budget/inconnue",
                        "api/budget/inconnue"), requete);

        assertThat(reponse.getStatusCode().value()).isEqualTo(404);
        assertThat(reponse.getBody()).containsEntry("code", "ROUTE_INCONNUE");
    }

    @Test
    @DisplayName("Une méthode HTTP refusée rend 405 et dit celles que la route accepte")
    void methodeRefusee() throws Exception {
        api().perform(get("/essai/json")).andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", "POST"))
                .andExpect(jsonPath("$.code").value("METHODE_NON_AUTORISEE"));
    }

    @Test
    @DisplayName("Un corps d'un format non lu rend 415")
    void formatRefuse() throws Exception {
        api().perform(post("/essai/json").contentType(MediaType.APPLICATION_XML).content("<a/>"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("FORMAT_NON_PRIS_EN_CHARGE"));
    }

    @Test
    @DisplayName("Une pièce absente rend 400 et nomme la pièce attendue")
    void pieceAbsente() throws Exception {
        api().perform(multipart("/essai/piece").file(new MockMultipartFile("autre", new byte[]{1})))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REQUETE_INVALIDE"))
                .andExpect(jsonPath("$.message").value("L'élément « document » est obligatoire."));
    }

    @Test
    @DisplayName("Un paramètre absent rend 400 et le nomme en français, sans type Java (#278)")
    void parametreAbsent() throws Exception {
        api().perform(get("/essai/parametre")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REQUETE_INVALIDE"))
                .andExpect(jsonPath("$.message").value("Le paramètre « annee » est obligatoire."));
    }

    private MockMvc api() {
        return MockMvcBuilders.standaloneSetup(new RoutesEssai()).setControllerAdvice(gestionnaire).build();
    }

    @RestController
    static class RoutesEssai {
        @PostMapping(value = "/essai/json", consumes = MediaType.APPLICATION_JSON_VALUE)
        void json(@RequestBody Map<String, Object> corps) {
        }

        @PostMapping(value = "/essai/piece", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
        void piece(@RequestPart("document") MultipartFile document) {
        }

        @GetMapping("/essai/parametre")
        void parametre(@RequestParam("annee") Integer annee) {
        }
    }
}
