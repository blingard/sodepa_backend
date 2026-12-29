package com.sodepa.erp.comptabilite.generale.infrastructure.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PlanComptableEtImmoCorrectifTest {

    @Test
    @DisplayName("planComptableOHADA.json respecte le SYSCOHADA révisé et contient les sous-comptes des schémas")
    void planComptableSyscohadaReviseEtSousComptesSchemas() throws Exception {
        Map<String, String> comptes = new HashMap<>();
        try (InputStream is = new ClassPathResource("planComptableOHADA.json").getInputStream()) {
            JsonNode root = new ObjectMapper().readTree(is);
            for (JsonNode classe : root) {
                collecter(classe.path("comptes"), comptes);
            }
        }

        assertThat(comptes.get("11")).containsIgnoringCase("Réserves");
        assertThat(comptes.get("12")).containsIgnoringCase("Report à nouveau");
        assertThat(comptes.get("13")).containsIgnoringCase("Résultat net");
        assertThat(comptes.get("245")).containsIgnoringCase("transport");
        assertThat(comptes.get("31")).containsIgnoringCase("Marchandises");
        assertThat(comptes.get("36")).containsIgnoringCase("Produits finis");
        assertThat(comptes.get("441")).containsIgnoringCase("impôt sur les bénéfices");
        assertThat(comptes.get("444")).containsIgnoringCase("TVA due");
        assertThat(comptes.get("445")).containsIgnoringCase("TVA récupérable");
        assertThat(comptes.get("66")).containsIgnoringCase("personnel");
        assertThat(comptes.get("67")).containsIgnoringCase("financiers");
        assertThat(comptes.get("71")).containsIgnoringCase("Subventions d'exploitation");
        assertThat(comptes.get("73")).containsIgnoringCase("Variations des stocks");

        for (String codeSchema : List.of(
                "2191", "4011", "4111", "4431", "4452", "4472", "5211", "5711", "6011", "7011", "7217")) {
            assertThat(comptes).as("Le compte de schéma %s doit exister dans planComptableOHADA.json", codeSchema)
                    .containsKey(codeSchema);
        }
    }

    @Test
    @DisplayName("deriverCompteAmortissement ne génère jamais un compte anormal à 7 chiffres (2840000)")
    void deriverCompteAmortissementConforme() {
        assertThat(ImmobilisationAdapter.deriverCompteAmortissement("245")).isEqualTo("2845");
        assertThat(ImmobilisationAdapter.deriverCompteAmortissement("240000")).isEqualTo("2840");
        assertThat(ImmobilisationAdapter.deriverCompteAmortissement("2845")).isEqualTo("2845");
        assertThat(ImmobilisationAdapter.deriverCompteAmortissement(null)).isEqualTo("2844");
    }

    private static void collecter(JsonNode array, Map<String, String> acc) {
        for (JsonNode n : array) {
            acc.put(n.get("code").asText(), n.get("intitule").asText());
            if (n.has("sousComptes")) {
                collecter(n.path("sousComptes"), acc);
            }
        }
    }
}
