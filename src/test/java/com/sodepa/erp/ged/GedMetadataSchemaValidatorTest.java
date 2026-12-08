package com.sodepa.erp.ged;

import com.sodepa.erp.ged.core.application.GedMetadataSchemaValidator;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("Validation JSON Schema GED : types, contraintes et garde-fous anti-SSRF / anti-ReDoS")
class GedMetadataSchemaValidatorTest {

    private final GedMetadataSchemaValidator validator = new GedMetadataSchemaValidator();

    private static Map<String, Object> communiqueSchema() {
        return Map.of(
                "type", "object",
                "required", List.of("objet", "directionResponsable"),
                "additionalProperties", false,
                "properties", Map.of(
                        "objet", Map.of("type", "string", "minLength", 5, "maxLength", 200),
                        "directionResponsable", Map.of("type", "string", "enum", List.of("DG", "DAF", "DPC", "SDRH")),
                        "dateCloture", Map.of("type", "string", "format", "date"),
                        "contactEmail", Map.of("type", "string", "format", "email"),
                        "montantEstime", Map.of("type", "number", "minimum", 0, "maximum", 1_000_000_000),
                        "reference", Map.of("type", "string", "pattern", "^AO-[0-9]{4}-[0-9]{3}$")
                )
        );
    }

    @Test
    @DisplayName("Valide un schéma sain et accepte des métadonnées conformes")
    void validSchemaAndMetadataPass() {
        Map<String, Object> schema = communiqueSchema();
        assertDoesNotThrow(() -> validator.validateSchemaDefinition(schema));

        Map<String, Object> metadata = Map.of(
                "objet", "Avis d'appel d'offres équipement abattoir Yaoundé",
                "directionResponsable", "DAF",
                "dateCloture", "2026-12-31",
                "contactEmail", "marches@sodepa.cm",
                "montantEstime", 45_000_000,
                "reference", "AO-2026-014"
        );
        assertDoesNotThrow(() -> validator.validateMetadata(schema, metadata));
    }

    @Test
    @DisplayName("Rejette toute référence $ref externe (anti-SSRF) et regex à quantificateurs imbriqués (anti-ReDoS)")
    void rejectsExternalRefsAndRedosPatterns() {
        assertThrows(GedValidationException.class, () -> validator.validateSchemaDefinition(Map.of(
                "type", "object",
                "properties", Map.of("x", Map.of("$ref", "http://169.254.169.254/latest/meta-data"))
        )));

        assertThrows(GedValidationException.class, () -> validator.validateSchemaDefinition(Map.of(
                "type", "object",
                "properties", Map.of("x", Map.of("type", "string", "pattern", "(a+)+$"))
        )));

        assertThrows(GedValidationException.class, () -> validator.validateSchemaDefinition(Map.of(
                "type", "array"
        )));
    }

    @Test
    @DisplayName("Rejette champs obligatoires manquants, propriétés hors schéma, enums invalides et mauvais formats")
    void rejectsInvalidMetadataValues() {
        Map<String, Object> schema = communiqueSchema();

        // Champ obligatoire manquant
        assertThrows(GedValidationException.class, () -> validator.validateMetadata(schema, Map.of(
                "objet", "Objet valide mais direction manquante"
        )));

        // Champ non autorisé (additionalProperties=false)
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("objet", "Appel d'offres SODEPA");
        extra.put("directionResponsable", "DG");
        extra.put("champPirate", "inject");
        assertThrows(GedValidationException.class, () -> validator.validateMetadata(schema, extra));

        // Enum invalide
        assertThrows(GedValidationException.class, () -> validator.validateMetadata(schema, Map.of(
                "objet", "Appel d'offres SODEPA",
                "directionResponsable", "INCONNU"
        )));

        // Format date invalide
        assertThrows(GedValidationException.class, () -> validator.validateMetadata(schema, Map.of(
                "objet", "Appel d'offres SODEPA",
                "directionResponsable", "DG",
                "dateCloture", "31/12/2026"
        )));

        // Pattern non respecté
        assertThrows(GedValidationException.class, () -> validator.validateMetadata(schema, Map.of(
                "objet", "Appel d'offres SODEPA",
                "directionResponsable", "DG",
                "reference", "MAUVAIS-FORMAT"
        )));

        // Minimum négatif
        assertThrows(GedValidationException.class, () -> validator.validateMetadata(schema, Map.of(
                "objet", "Appel d'offres SODEPA",
                "directionResponsable", "DG",
                "montantEstime", -50
        )));
    }
}
