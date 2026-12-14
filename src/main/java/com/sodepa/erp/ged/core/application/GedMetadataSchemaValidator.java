package com.sodepa.erp.ged.core.application;

import com.sodepa.erp.ged.core.domain.GedValidationException;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Validateur pur Java de définitions JSON Schema et de métadonnées dynamiques GED.
 * <p>
 * Bloque les références {@code $ref} externes (anti-SSRF) et limite la complexité
 * des motifs regex (anti-ReDoS) sans dépendance externe lourde.
 * </p>
 */
@Component
public class GedMetadataSchemaValidator {

    private static final int MAX_PROPERTIES = 100;
    private static final int MAX_REGEX_LENGTH = 200;
    private static final int MAX_DEPTH = 6;
    private static final Set<String> ALLOWED_TYPES = Set.of("string", "integer", "number", "boolean", "array", "object");
    private static final Set<String> ALLOWED_FORMATS = Set.of("date", "email");
    private static final Pattern SIMPLE_EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern NESTED_QUANTIFIER_RISK = Pattern.compile("\\([^)]*[+*][^)]*\\)[+*?]|\\{\\d{3,}");

    public void validateSchemaDefinition(Map<String, Object> schema) {
        if (schema == null || schema.isEmpty()) {
            return;
        }
        guardNoExternalRefs(schema, 0);

        Object schemaType = schema.get("type");
        if (schemaType != null && !"object".equals(schemaType)) {
            throw new GedValidationException("Le schéma de métadonnées doit déclarer type = \"object\".");
        }
        Object additional = schema.get("additionalProperties");
        if (additional != null && !(additional instanceof Boolean)) {
            throw new GedValidationException("additionalProperties doit être un booléen dans le schéma JSON.");
        }
        Object requiredObj = schema.get("required");
        if (requiredObj != null) {
            if (!(requiredObj instanceof List<?> requiredList)) {
                throw new GedValidationException("Le champ 'required' du schéma doit être une liste de noms de champs.");
            }
            for (Object item : requiredList) {
                if (!(item instanceof String s) || s.isBlank()) {
                    throw new GedValidationException("Chaque entrée de 'required' doit être un nom de propriété non vide.");
                }
            }
        }
        Object propsObj = schema.get("properties");
        if (propsObj != null) {
            Map<String, Object> properties = asStringKeyMap(propsObj, "'properties' doit être un objet JSON.");
            if (properties.size() > MAX_PROPERTIES) {
                throw new GedValidationException("Nombre maximal de propriétés dépassé (" + MAX_PROPERTIES + ").");
            }
            for (Map.Entry<String, Object> entry : properties.entrySet()) {
                Map<String, Object> propDef = asStringKeyMap(entry.getValue(),
                        "Définition invalide pour la propriété '" + entry.getKey() + "'.");
                validatePropertyDefinition(entry.getKey(), propDef);
            }
        }
    }

    public void validateMetadata(Map<String, Object> schema, Map<String, Object> metadata) {
        validateMetadata(schema, metadata, true);
    }

    /**
     * Comme {@link #validateMetadata(Map, Map)}, les champs obligatoires en
     * moins quand {@code exigerObligatoires} est faux : un brouillon généré
     * depuis un modèle se complète ensuite, mais ce qui est saisi doit déjà
     * avoir le bon format.
     */
    public void validateMetadata(Map<String, Object> schema, Map<String, Object> metadata, boolean exigerObligatoires) {
        Map<String, Object> safeMetadata = metadata == null ? Map.of() : metadata;
        if (safeMetadata.size() > MAX_PROPERTIES) {
            throw new GedValidationException("Trop de champs de métadonnées soumis (max " + MAX_PROPERTIES + ").");
        }
        if (schema == null || schema.isEmpty()) {
            return;
        }
        validateSchemaDefinition(schema);

        if (Boolean.FALSE.equals(schema.get("additionalProperties"))) {
            Map<String, Object> declared = schema.get("properties") != null
                    ? asStringKeyMap(schema.get("properties"), "'properties' invalide.")
                    : Map.of();
            for (String key : safeMetadata.keySet()) {
                if (!declared.containsKey(key)) {
                    throw new GedValidationException("Champ de métadonnées non autorisé par le schéma : " + key);
                }
            }
        }

        if (exigerObligatoires && schema.get("required") instanceof List<?> reqList) {
            for (Object req : reqList) {
                String fieldName = String.valueOf(req);
                Object val = safeMetadata.get(fieldName);
                if (val == null || (val instanceof String s && s.isBlank())) {
                    throw new GedValidationException("Champ de métadonnée obligatoire manquant : " + fieldName);
                }
            }
        }

        if (schema.get("properties") != null) {
            Map<String, Object> properties = asStringKeyMap(schema.get("properties"), "'properties' invalide.");
            for (Map.Entry<String, Object> entry : properties.entrySet()) {
                String fieldName = entry.getKey();
                if (!safeMetadata.containsKey(fieldName) || safeMetadata.get(fieldName) == null) {
                    continue;
                }
                Map<String, Object> propDef = asStringKeyMap(entry.getValue(), "Définition invalide.");
                validateFieldValue(fieldName, safeMetadata.get(fieldName), propDef);
            }
        }
    }

    private void validatePropertyDefinition(String name, Map<String, Object> propDef) {
        Object typeObj = propDef.get("type");
        if (!(typeObj instanceof String typeStr) || !ALLOWED_TYPES.contains(typeStr)) {
            throw new GedValidationException("Type JSON Schema invalide pour '" + name + "' : " + typeObj);
        }
        Object enumObj = propDef.get("enum");
        if (enumObj != null && (!(enumObj instanceof List<?> list) || list.isEmpty())) {
            throw new GedValidationException("La contrainte 'enum' de '" + name + "' doit être une liste non vide.");
        }
        Integer minLen = asOptionalInt(propDef.get("minLength"), name, "minLength");
        Integer maxLen = asOptionalInt(propDef.get("maxLength"), name, "maxLength");
        if (minLen != null && minLen < 0) {
            throw new GedValidationException("minLength négatif interdit pour '" + name + "'.");
        }
        if (maxLen != null && maxLen < 0) {
            throw new GedValidationException("maxLength négatif interdit pour '" + name + "'.");
        }
        if (minLen != null && maxLen != null && minLen > maxLen) {
            throw new GedValidationException("minLength > maxLength pour '" + name + "'.");
        }
        Double min = asOptionalDouble(propDef.get("minimum"), name, "minimum");
        Double max = asOptionalDouble(propDef.get("maximum"), name, "maximum");
        if (min != null && max != null && min > max) {
            throw new GedValidationException("minimum > maximum pour '" + name + "'.");
        }
        Object patternObj = propDef.get("pattern");
        if (patternObj != null) {
            if (!(patternObj instanceof String regex) || regex.length() > MAX_REGEX_LENGTH) {
                throw new GedValidationException("Motif regex invalide ou trop long (> " + MAX_REGEX_LENGTH + ") pour '" + name + "'.");
            }
            if (NESTED_QUANTIFIER_RISK.matcher(regex).find()) {
                throw new GedValidationException("Motif regex à risque de retour sur trace excessif (ReDoS) rejeté pour '" + name + "'.");
            }
            try {
                Pattern.compile(regex);
            } catch (PatternSyntaxException ex) {
                throw new GedValidationException("Syntaxe regex invalide pour '" + name + "' : " + ex.getDescription(), ex);
            }
        }
        Object formatObj = propDef.get("format");
        if (formatObj != null && (!(formatObj instanceof String fmt) || !ALLOWED_FORMATS.contains(fmt))) {
            throw new GedValidationException("Format JSON Schema non supporté pour '" + name + "' : " + formatObj);
        }
    }

    private void validateFieldValue(String fieldName, Object value, Map<String, Object> propDef) {
        String expectedType = String.valueOf(propDef.get("type"));
        switch (expectedType) {
            case "string" -> {
                if (!(value instanceof String str)) {
                    throw new GedValidationException("Le champ '" + fieldName + "' doit être une chaîne de caractères.");
                }
                Integer minLen = asOptionalInt(propDef.get("minLength"), fieldName, "minLength");
                Integer maxLen = asOptionalInt(propDef.get("maxLength"), fieldName, "maxLength");
                if (minLen != null && str.length() < minLen) {
                    throw new GedValidationException("Le champ '" + fieldName + "' doit contenir au moins " + minLen + " caractères.");
                }
                if (maxLen != null && str.length() > maxLen) {
                    throw new GedValidationException("Le champ '" + fieldName + "' dépasse " + maxLen + " caractères.");
                }
                if (propDef.get("pattern") instanceof String regex && !Pattern.compile(regex).matcher(str).matches()) {
                    throw new GedValidationException("Le champ '" + fieldName + "' ne respecte pas le format attendu.");
                }
                if (propDef.get("format") instanceof String fmt) {
                    validateFormat(fieldName, str, fmt);
                }
            }
            case "integer" -> {
                if (!(value instanceof Integer || value instanceof Long)) {
                    throw new GedValidationException("Le champ '" + fieldName + "' doit être un entier.");
                }
                validateNumericBounds(fieldName, ((Number) value).doubleValue(), propDef);
            }
            case "number" -> {
                if (!(value instanceof Number num)) {
                    throw new GedValidationException("Le champ '" + fieldName + "' doit être numérique.");
                }
                validateNumericBounds(fieldName, num.doubleValue(), propDef);
            }
            case "boolean" -> {
                if (!(value instanceof Boolean)) {
                    throw new GedValidationException("Le champ '" + fieldName + "' doit être un booléen.");
                }
            }
            case "array" -> {
                if (!(value instanceof Collection<?>)) {
                    throw new GedValidationException("Le champ '" + fieldName + "' doit être un tableau.");
                }
            }
            case "object" -> {
                if (!(value instanceof Map<?, ?>)) {
                    throw new GedValidationException("Le champ '" + fieldName + "' doit être un objet.");
                }
            }
            default -> throw new GedValidationException("Type non géré : " + expectedType);
        }

        if (propDef.get("enum") instanceof List<?> allowedValues) {
            Set<Object> enumSet = new HashSet<>(allowedValues);
            if (!enumSet.contains(value)) {
                throw new GedValidationException("Valeur non autorisée pour '" + fieldName + "' : " + value);
            }
        }
    }

    private void validateFormat(String fieldName, String value, String format) {
        if ("date".equals(format)) {
            try {
                LocalDate.parse(value);
            } catch (DateTimeParseException ex) {
                throw new GedValidationException("Date ISO attendue (YYYY-MM-DD) pour '" + fieldName + "'.", ex);
            }
        } else if ("email".equals(format)) {
            if (!SIMPLE_EMAIL.matcher(value).matches()) {
                throw new GedValidationException("Adresse email invalide pour '" + fieldName + "'.");
            }
        }
    }

    private void validateNumericBounds(String fieldName, double num, Map<String, Object> propDef) {
        Double min = asOptionalDouble(propDef.get("minimum"), fieldName, "minimum");
        Double max = asOptionalDouble(propDef.get("maximum"), fieldName, "maximum");
        if (min != null && num < min) {
            throw new GedValidationException("Le champ '" + fieldName + "' doit être >= " + min + ".");
        }
        if (max != null && num > max) {
            throw new GedValidationException("Le champ '" + fieldName + "' doit être <= " + max + ".");
        }
    }

    private void guardNoExternalRefs(Object node, int depth) {
        if (depth > MAX_DEPTH) {
            throw new GedValidationException("Profondeur maximale du schéma JSON dépassée (" + MAX_DEPTH + ").");
        }
        if (node instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> e : map.entrySet()) {
                String k = String.valueOf(e.getKey());
                if ("$ref".equals(k)) {
                    throw new GedValidationException("Les références '$ref' (notamment externes) sont interdites dans les schémas GED.");
                }
                if (e.getValue() instanceof String s && (s.contains("http://") || s.contains("https://") || s.contains("file://"))) {
                    if ("$schema".equals(k)) {
                        continue;
                    }
                    throw new GedValidationException("URI externe interdite dans la définition du schéma JSON.");
                }
                guardNoExternalRefs(e.getValue(), depth + 1);
            }
        } else if (node instanceof List<?> list) {
            for (Object item : list) {
                guardNoExternalRefs(item, depth + 1);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asStringKeyMap(Object obj, String message) {
        if (!(obj instanceof Map<?, ?> raw)) {
            throw new GedValidationException(message);
        }
        return (Map<String, Object>) raw;
    }

    private static Integer asOptionalInt(Object obj, String field, String constraint) {
        if (obj == null) {
            return null;
        }
        if (obj instanceof Number n) {
            return n.intValue();
        }
        throw new GedValidationException("Contrainte '" + constraint + "' invalide sur '" + field + "'.");
    }

    private static Double asOptionalDouble(Object obj, String field, String constraint) {
        if (obj == null) {
            return null;
        }
        if (obj instanceof Number n) {
            return n.doubleValue();
        }
        throw new GedValidationException("Contrainte '" + constraint + "' invalide sur '" + field + "'.");
    }
}
