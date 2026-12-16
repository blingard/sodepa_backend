package com.sodepa.erp.ged.adapters.sodepa;

import com.sodepa.erp.ged.core.infrastructure.entities.GedTypeDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedTypeDocumentRepository;
import com.sodepa.erp.workflow.application.ChampsModifiables;
import com.sodepa.erp.workflow.application.creation.ChampsDocumentGed;
import com.sodepa.erp.workflow.presentation.responses.ChampModifiableResponse;
import com.sodepa.erp.workflow.presentation.responses.ChampModifiableResponse.TypeChamp;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Champs de métadonnées qu'une étape de circuit peut demander sur un document
 * GED : ceux que déclarent, dans leur schéma JSON, les types de document
 * rattachés à ce circuit.
 *
 * <p>Les propriétés simples sont proposées (texte, date, nombre, oui/non,
 * liste fixe) ; les objets et tableaux ne le sont pas. Une clé déclarée par
 * plusieurs types n'est proposée qu'une fois, telle que la décrit le premier.</p>
 */
@Component
@RequiredArgsConstructor
public class SodepaGedChampsDocumentCircuit implements ChampsDocumentGed {

    private final GedTypeDocumentRepository typeDocumentRepository;

    @Override
    @Transactional(readOnly = true)
    public List<ChampModifiableResponse> champsDuCircuit(UUID circuitId) {
        if (circuitId == null) {
            return List.of();
        }
        Map<String, ChampModifiableResponse> parCle = new LinkedHashMap<>();
        for (GedTypeDocumentEntity type : typeDocumentRepository.findAllByWorkflowDefIdOrderByLibelleAsc(circuitId)) {
            champsDuSchema(type.getMetadataSchema()).forEach(c -> parCle.putIfAbsent(c.cle(), c));
        }
        return List.copyOf(parCle.values());
    }

    /** Champs simples d'un schéma JSON de métadonnées, dans l'ordre de ses propriétés. */
    public static List<ChampModifiableResponse> champsDuSchema(Map<String, Object> schema) {
        if (schema == null || !(schema.get("properties") instanceof Map<?, ?> proprietes)) {
            return List.of();
        }
        Set<String> obligatoires = schema.get("required") instanceof List<?> liste
                ? liste.stream().filter(Objects::nonNull).map(Object::toString).collect(Collectors.toSet())
                : Set.of();
        List<ChampModifiableResponse> champs = new ArrayList<>();
        proprietes.forEach((cle, definition) -> {
            if (cle != null && definition instanceof Map<?, ?> def) {
                String nom = cle.toString();
                ChampModifiableResponse champ = decrire(nom, def, obligatoires.contains(nom));
                if (champ != null) {
                    champs.add(champ);
                }
            }
        });
        return List.copyOf(champs);
    }

    private static ChampModifiableResponse decrire(String cle, Map<?, ?> def, boolean obligatoire) {
        String libelle = libelle(cle, def);
        if (def.get("enum") instanceof List<?> valeurs && !valeurs.isEmpty()) {
            List<String> possibles = valeurs.stream().filter(Objects::nonNull).map(Object::toString).toList();
            return new ChampModifiableResponse(cle, libelle, TypeChamp.LISTE, null, obligatoire, possibles,
                    null, false, null);
        }
        String type = type(def.get("type"));
        TypeChamp nature = switch (type) {
            case "string" -> switch (String.valueOf(def.get("format"))) {
                case "date" -> TypeChamp.DATE;
                case "date-time" -> TypeChamp.DATE_HEURE;
                default -> TypeChamp.TEXTE;
            };
            case "number", "integer" -> TypeChamp.NOMBRE;
            case "boolean" -> TypeChamp.BOOLEEN;
            default -> null;
        };
        if (nature == null) {
            return null;
        }
        Integer longueurMax = nature == TypeChamp.TEXTE && def.get("maxLength") instanceof Number n ? n.intValue() : null;
        return new ChampModifiableResponse(cle, libelle, nature, null, obligatoire, List.of(), null, false, longueurMax);
    }

    /** Type JSON d'une propriété : le premier non nul s'il y en a plusieurs ; texte s'il n'est pas dit. */
    private static String type(Object type) {
        if (type instanceof List<?> types) {
            return types.stream().filter(Objects::nonNull).map(Object::toString)
                    .filter(t -> !"null".equals(t)).findFirst().orElse("string");
        }
        return type != null ? type.toString() : "string";
    }

    private static String libelle(String cle, Map<?, ?> def) {
        for (String attribut : List.of("title", "description")) {
            if (def.get(attribut) instanceof String texte && !texte.isBlank()) {
                return texte.trim();
            }
        }
        return ChampsModifiables.libelle(cle);
    }
}
