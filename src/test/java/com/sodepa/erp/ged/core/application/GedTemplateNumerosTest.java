package com.sodepa.erp.ged.core.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sodepa.erp.ged.core.domain.GedValidationException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Un brouillon généré depuis un modèle : métadonnées facultatives, numéro de bordereau attribué. */
class GedTemplateNumerosTest {

    private static final Map<String, Object> BORDEREAU = Map.of(
            "type", "object",
            "required", List.of("numeroBordereau"),
            "properties", Map.of(
                    "numeroBordereau", Map.of("type", "string", "maxLength", 80),
                    "nombreCourriers", Map.of("type", "integer", "minimum", 1)));

    @Test
    void numeroLaisseVideAttribueParLeServeur() {
        assertThat(GedTemplateMergeService.completerNumeros(BORDEREAU, Map.of(), "BT/DG/2026/0007"))
                .containsEntry("numeroBordereau", "BT/DG/2026/0007");
        assertThat(GedTemplateMergeService.completerNumeros(BORDEREAU, Map.of("numeroBordereau", " "), "BT-7"))
                .containsEntry("numeroBordereau", "BT-7");
    }

    @Test
    void numeroSaisiConserve() {
        assertThat(GedTemplateMergeService.completerNumeros(BORDEREAU, Map.of("numeroBordereau", "B-42"), "BT-7"))
                .containsEntry("numeroBordereau", "B-42");
    }

    @Test
    void champAbsentDuTypeNonAjoute() {
        Map<String, Object> note = Map.of("type", "object", "properties", Map.of("objet", Map.of("type", "string")));
        assertThat(GedTemplateMergeService.completerNumeros(note, Map.of(), "NS-1")).isEmpty();
        assertThat(GedTemplateMergeService.completerNumeros(null, null, "NS-1")).isEmpty();
    }

    @Test
    void brouillonSansObligatoiresMaisAuBonFormat() {
        GedMetadataSchemaValidator validateur = new GedMetadataSchemaValidator();
        assertThatCode(() -> validateur.validateMetadata(BORDEREAU, Map.of(), false)).doesNotThrowAnyException();
        assertThatThrownBy(() -> validateur.validateMetadata(BORDEREAU, Map.of(), true))
                .isInstanceOf(GedValidationException.class);
        assertThatThrownBy(() -> validateur.validateMetadata(BORDEREAU, Map.of("nombreCourriers", 0), false))
                .isInstanceOf(GedValidationException.class);
    }
}
