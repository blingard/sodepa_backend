package com.sodepa.erp.budgetaire.structure.infrastructure.adapter.circuit;

import com.sodepa.erp.budgetaire.structure.application.inputs.CreerStructureInput;
import com.sodepa.erp.budgetaire.structure.infrastructure.adapter.StructureBudgetaireAdapter;
import com.sodepa.erp.budgetaire.structure.infrastructure.adapter.regles.RegleCreationStructure;
import com.sodepa.erp.organigramme.infrastructure.adapter.circuit.PostesReferencesCircuit;
import com.sodepa.erp.organigramme.infrastructure.adapter.circuit.UnitesReferencesCircuit;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

/**
 * Déclaration d'une structure budgétaire par une étape de circuit : ordonnateur
 * de l'unité et service d'engagement subordonné sont contrôlés par le module.
 */
@Component
@RequiredArgsConstructor
public class StructureBudgetaireCreateurCircuit
        implements CreateurEntite<StructureBudgetaireCreateurCircuit.CreationStructureBudgetaireCircuit> {

    public record CreationStructureBudgetaireCircuit(
            @NotNull UUID uniteId,
            @NotNull UUID ordonnateurPosteId,
            @NotNull UUID serviceEngagementUniteId
    ) {
    }

    private final StructureBudgetaireAdapter structureBudgetaireAdapter;
    private final RegleCreationStructure regleStructure;
    private final UniteOrganisationnelleRepository uniteRepository;
    private final PosteRepository posteRepository;

    @Override
    public String type() {
        return "BUDGET_STRUCTURE";
    }

    @Override
    public Class<CreationStructureBudgetaireCircuit> formulaire() {
        return CreationStructureBudgetaireCircuit.class;
    }

    @Override
    public Map<String, ReferenceCible> references() {
        return Map.of(
                "uniteId", ReferenceCible.parId(UnitesReferencesCircuit.TYPE),
                "ordonnateurPosteId", ReferenceCible.parId(PostesReferencesCircuit.TYPE),
                "serviceEngagementUniteId", ReferenceCible.parId(UnitesReferencesCircuit.TYPE));
    }

    /**
     * Même contrôle que l'API : unité, ordonnateur et service, unité déjà
     * déclarée. Une référence peut naître dans le même circuit : ses refus
     * attendent alors la création.
     */
    @Override
    public RegleDeCreation<CreationStructureBudgetaireCircuit> regle() {
        return regleStructure.pour(StructureBudgetaireCreateurCircuit::entree)
                .sansRefusSi(f -> !uniteRepository.existsById(f.uniteId())
                        || !posteRepository.existsById(f.ordonnateurPosteId())
                        || !uniteRepository.existsById(f.serviceEngagementUniteId()));
    }

    @Override
    public String creer(CreationStructureBudgetaireCircuit f, ContexteCreation contexte) {
        return structureBudgetaireAdapter.creerDepuisCircuit(entree(f), contexte.makerId(), contexte.checkerId()).toString();
    }

    private static CreerStructureInput entree(CreationStructureBudgetaireCircuit f) {
        return new CreerStructureInput(f.uniteId(), f.ordonnateurPosteId(), f.serviceEngagementUniteId());
    }
}
