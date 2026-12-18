package com.sodepa.erp.dashboard;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.dashboard.infrastructure.entities.FamilleReferentielEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Les familles du référentiel rendent le libellé de leur sous-domaine (REF-01 à REF-07), en lecture seule. */
class LibelleSousDomaineTest {

    @Test
    @DisplayName("libellé du sous-domaine rendu avec la famille ; code inconnu rendu tel quel ; ignoré en entrée")
    @SuppressWarnings("unchecked")
    void libelleRendu() throws Exception {
        ObjectMapper json = new ObjectMapper().findAndRegisterModules();
        FamilleReferentielEntity famille = FamilleReferentielEntity.builder().code("FAM-ZOO-ESP")
                .libelle("Espèces animales").sousDomaine("REF-03").proprietaireMetier("DPA").build();

        Map<String, Object> rendu = json.convertValue(famille, Map.class);
        assertThat(rendu).containsEntry("sousDomaine", "REF-03")
                .containsEntry("sousDomaineLibelle", "Référentiels métiers et techniques");
        assertThat(FamilleReferentielEntity.LIBELLES_SOUS_DOMAINES).containsOnlyKeys(
                "REF-01", "REF-02", "REF-03", "REF-04", "REF-05", "REF-06", "REF-07");

        famille.setSousDomaine("REF-99");
        assertThat(famille.getSousDomaineLibelle()).isEqualTo("REF-99");

        FamilleReferentielEntity lue = json.readValue(
                "{\"sousDomaine\":\"REF-05\",\"sousDomaineLibelle\":\"autre\"}", FamilleReferentielEntity.class);
        assertThat(lue.getSousDomaineLibelle()).isEqualTo("Tiers et partenaires");
    }
}
