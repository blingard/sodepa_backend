package com.sodepa.erp.budgetaire.ligne.infrastructure.adapter;

import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.repo.ElementProgrammatiqueRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Ascendants et descendants d'un élément de la nomenclature.
 *
 * <p>
 * L'arbre n'a que quatre niveaux (programme → action → activité → tâche) :
 * le parcours prend au plus trois requêtes dans chaque sens.
 * </p>
 */
@Component
@RequiredArgsConstructor
public class BrancheNomenclature {

    /** Garde-fou contre une boucle dans les données : l'arbre n'a que quatre niveaux. */
    private static final int PROFONDEUR_MAX = 10;

    private final ElementProgrammatiqueRepository elementRepository;

    /** Parents, grands-parents… de l'élément, sans lui. */
    public Set<UUID> ascendants(ElementProgrammatiqueEntity element) {
        Set<UUID> ids = new LinkedHashSet<>();
        UUID parentId = element.getParentId();
        while (parentId != null && ids.size() < PROFONDEUR_MAX && ids.add(parentId)) {
            parentId = elementRepository.findById(parentId).map(ElementProgrammatiqueEntity::getParentId).orElse(null);
        }
        return ids;
    }

    /** Enfants, petits-enfants… de l'élément, actifs ou non, sans lui. */
    public Set<UUID> descendants(UUID elementId) {
        Set<UUID> ids = new HashSet<>();
        Set<UUID> niveau = Set.of(elementId);
        for (int i = 0; i < PROFONDEUR_MAX && !niveau.isEmpty(); i++) {
            List<ElementProgrammatiqueEntity> enfants = elementRepository.findByParentIdIn(niveau);
            Set<UUID> suivant = new HashSet<>();
            for (ElementProgrammatiqueEntity enfant : enfants) {
                if (ids.add(enfant.getId())) {
                    suivant.add(enfant.getId());
                }
            }
            niveau = suivant;
        }
        return ids;
    }
}
