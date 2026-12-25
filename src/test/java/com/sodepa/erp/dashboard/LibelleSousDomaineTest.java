package com.sodepa.erp.dashboard;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.dashboard.application.GouvernanceMdmService;
import com.sodepa.erp.dashboard.presentation.responses.SousDomaineReferentielResponse;
import com.sodepa.erp.dashboard.presentation.rest.GouvernanceMdmRestController;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.dashboard.infrastructure.entities.FamilleReferentielEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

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

    @Test
    @DisplayName("GET /api/gouvernance-mdm/sous-domaines : codes et libellés triés, même source que sousDomaineLibelle")
    @SuppressWarnings("unchecked")
    void sousDomainesServis() throws Exception {
        UtilsService utils = mock(UtilsService.class);
        var constructeur = GouvernanceMdmService.class.getConstructors()[0];
        Object[] arguments = new Object[constructeur.getParameterCount()];
        for (int i = 0; i < arguments.length; i++) {
            Class<?> type = constructeur.getParameterTypes()[i];
            arguments[i] = type == UtilsService.class ? utils : type.isPrimitive() ? null : mock(type);
        }
        GouvernanceMdmService service = (GouvernanceMdmService) constructeur.newInstance(arguments);
        List<SousDomaineReferentielResponse> sousDomaines = service.listerSousDomaines();

        verify(utils).hasPermission(Permissions.VIEW_REFERENTIEL_MDM);
        assertThat(sousDomaines).extracting(SousDomaineReferentielResponse::code)
                .containsExactly("REF-01", "REF-02", "REF-03", "REF-04", "REF-05", "REF-06", "REF-07");
        FamilleReferentielEntity famille = FamilleReferentielEntity.builder().build();
        sousDomaines.forEach(sd -> {
            famille.setSousDomaine(sd.code());
            assertThat(sd.libelle()).isEqualTo(famille.getSousDomaineLibelle()).isNotEqualTo(sd.code());
        });
        List<Map<String, Object>> rendu = new ObjectMapper().convertValue(sousDomaines, List.class);
        assertThat(rendu.get(2)).containsOnly(Map.entry("code", "REF-03"),
                Map.entry("libelle", "Référentiels métiers et techniques"));

        var route = GouvernanceMdmRestController.class.getMethod("listerSousDomaines");
        assertThat(route.getAnnotation(org.springframework.web.bind.annotation.GetMapping.class).value())
                .containsExactly("/sous-domaines");
        assertThat(route.getAnnotation(org.springframework.security.access.prepost.PreAuthorize.class).value())
                .isEqualTo("hasAuthority('VIEW_REFERENTIEL_MDM')");
    }
}
