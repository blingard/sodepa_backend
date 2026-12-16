package com.sodepa.erp.budgetaire.nomenclature.infrastructure.adapter.circuit;

import com.sodepa.erp.budgetaire.nomenclature.application.inputs.CreerElementInput;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.adapter.NomenclatureAdapter;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.repo.ElementProgrammatiqueRepository;
import com.sodepa.erp.user.infrastructure.adapter.circuit.UtilisateurReferencesCircuit;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

/**
 * Création d'un élément de la nomenclature programmatique par une étape de
 * circuit : niveau du parent et responsable d'un programme sont contrôlés par
 * le module. Les indicateurs s'ajoutent ensuite dans la nomenclature.
 */
@Component
@RequiredArgsConstructor
public class ElementNomenclatureCreateurCircuit
        implements CreateurEntite<ElementNomenclatureCreateurCircuit.CreationElementNomenclatureCircuit> {

    public record CreationElementNomenclatureCircuit(
            @NotBlank @Size(max = 30) String code,
            @NotBlank @Size(max = 255) String libelle,
            @Size(max = 1000) String description,
            @NotNull NiveauProgrammatique niveau,
            UUID parentId,
            UUID responsableId
    ) {
    }

    private final NomenclatureAdapter nomenclatureAdapter;
    private final ElementProgrammatiqueRepository elementRepository;
    private final UserRepository userRepository;

    @Override
    public String type() {
        return "BUDGET_NOMENCLATURE";
    }

    @Override
    public Class<CreationElementNomenclatureCircuit> formulaire() {
        return CreationElementNomenclatureCircuit.class;
    }

    @Override
    public Map<String, ReferenceCible> references() {
        return Map.of(
                "parentId", ReferenceCible.parId(ElementNomenclatureReferencesCircuit.TYPE),
                "responsableId", ReferenceCible.parId(UtilisateurReferencesCircuit.TYPE));
    }

    /** Une référence peut naître dans le même circuit : les règles sont alors celles de la création. */
    @Override
    public void verifier(CreationElementNomenclatureCircuit f) {
        if ((f.parentId() != null && !elementRepository.existsById(f.parentId()))
                || (f.responsableId() != null && !userRepository.existsById(f.responsableId()))) {
            return;
        }
        nomenclatureAdapter.controlerCreation(entree(f));
    }

    @Override
    public String creer(CreationElementNomenclatureCircuit f, ContexteCreation contexte) {
        return nomenclatureAdapter.creerDepuisCircuit(entree(f), contexte.makerId(), contexte.checkerId()).toString();
    }

    private static CreerElementInput entree(CreationElementNomenclatureCircuit f) {
        return new CreerElementInput(f.niveau(), f.code(), f.libelle(), f.description(), f.parentId(),
                f.responsableId());
    }
}
