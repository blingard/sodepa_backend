package com.sodepa.erp.budgetaire.nomenclature.infrastructure.adapter.circuit;

import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.repo.ElementProgrammatiqueRepository;
import com.sodepa.erp.workflow.application.creation.FournisseurReferences;
import com.sodepa.erp.workflow.application.creation.OptionReference;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** Éléments de nomenclature budgétaire actifs, pour les champs de circuit qui en désignent un. */
@Component
@RequiredArgsConstructor
public class ElementNomenclatureReferencesCircuit implements FournisseurReferences {

    public static final String TYPE = "BUDGET_NOMENCLATURE";

    private final ElementProgrammatiqueRepository elementRepository;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OptionReference> rechercher(String recherche, int max) {
        String filtre = recherche != null ? recherche.trim().toLowerCase(Locale.ROOT) : "";
        return elementRepository.findAll(Sort.by(Sort.Direction.ASC, "code")).stream()
                .filter(ElementProgrammatiqueEntity::isActif)
                .filter(e -> filtre.isEmpty()
                        || (e.getCode() != null && e.getCode().toLowerCase(Locale.ROOT).contains(filtre))
                        || (e.getLibelle() != null && e.getLibelle().toLowerCase(Locale.ROOT).contains(filtre)))
                .limit(Math.max(1, max))
                .map(ElementNomenclatureReferencesCircuit::option)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<OptionReference> trouver(String valeur, ReferenceCible.Cle cle) {
        if (valeur == null || valeur.isBlank()) {
            return Optional.empty();
        }
        String texte = valeur.trim();
        if (cle == ReferenceCible.Cle.CODE) {
            return elementRepository.findAll().stream()
                    .filter(e -> texte.equalsIgnoreCase(e.getCode()))
                    .findFirst()
                    .map(ElementNomenclatureReferencesCircuit::option);
        }
        return uuid(texte).flatMap(elementRepository::findById).map(ElementNomenclatureReferencesCircuit::option);
    }

    private static OptionReference option(ElementProgrammatiqueEntity e) {
        return new OptionReference(e.getId().toString(), e.getCode(),
                e.getCode() + " — " + e.getLibelle() + " (" + e.getNiveau().name() + ")");
    }

    private static Optional<UUID> uuid(String valeur) {
        try {
            return Optional.of(UUID.fromString(valeur));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
