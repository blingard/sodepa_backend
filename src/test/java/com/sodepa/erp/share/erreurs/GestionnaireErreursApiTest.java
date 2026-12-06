package com.sodepa.erp.share.erreurs;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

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
}
