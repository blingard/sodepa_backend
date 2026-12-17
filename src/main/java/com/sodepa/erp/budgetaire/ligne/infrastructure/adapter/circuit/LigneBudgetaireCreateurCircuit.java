package com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.circuit;

import com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.circuit.ExerciceBudgetaireReferencesCircuit;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.ligne.application.inputs.CreerLigneInput;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.regles.RegleCreationLigne;
import com.sodepa.erp.budgetaire.nature.infrastructure.adapter.circuit.NatureBudgetaireReferencesCircuit;
import com.sodepa.erp.budgetaire.nature.infrastructure.repo.NatureBudgetaireRepository;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.adapter.circuit.ElementNomenclatureReferencesCircuit;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.repo.ElementProgrammatiqueRepository;
import com.sodepa.erp.budgetaire.source.infrastructure.adapter.circuit.SourceFinancementReferencesCircuit;
import com.sodepa.erp.budgetaire.source.infrastructure.repo.SourceFinancementRepository;
import com.sodepa.erp.budgetaire.structure.infrastructure.adapter.circuit.StructureBudgetaireReferencesCircuit;
import com.sodepa.erp.budgetaire.structure.infrastructure.repo.StructureBudgetaireRepository;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

/**
 * Création d'une ligne budgétaire par une étape de circuit : budget en
 * préparation, dimensions actives, source et crédit sont contrôlés par le module.
 */
@Component
@RequiredArgsConstructor
public class LigneBudgetaireCreateurCircuit
        implements CreateurEntite<LigneBudgetaireCreateurCircuit.CreationLigneBudgetaireCircuit> {

    public record CreationLigneBudgetaireCircuit(
            @NotNull UUID exerciceId,
            @NotNull UUID structureId,
            @NotNull UUID elementId,
            @NotNull UUID natureId,
            UUID sourceId,
            @NotNull @Min(0) Long creditInitial
    ) {
    }

    private final LigneBudgetaireAdapter ligneBudgetaireAdapter;
    private final RegleCreationLigne regleLigne;
    private final ExerciceBudgetaireRepository exerciceRepository;
    private final StructureBudgetaireRepository structureRepository;
    private final ElementProgrammatiqueRepository elementRepository;
    private final NatureBudgetaireRepository natureRepository;
    private final SourceFinancementRepository sourceRepository;

    @Override
    public String type() {
        return "BUDGET_LIGNE";
    }

    @Override
    public Class<CreationLigneBudgetaireCircuit> formulaire() {
        return CreationLigneBudgetaireCircuit.class;
    }

    @Override
    public Map<String, ReferenceCible> references() {
        return Map.of(
                "exerciceId", ReferenceCible.parId(ExerciceBudgetaireReferencesCircuit.TYPE),
                "structureId", ReferenceCible.parId(StructureBudgetaireReferencesCircuit.TYPE),
                "elementId", ReferenceCible.parId(ElementNomenclatureReferencesCircuit.TYPE),
                "natureId", ReferenceCible.parId(NatureBudgetaireReferencesCircuit.TYPE),
                "sourceId", ReferenceCible.parId(SourceFinancementReferencesCircuit.TYPE));
    }

    /**
     * Même contrôle que l'API : dimensions, source, crédit, combinaison déjà
     * budgétée. Une référence peut naître dans le même circuit : ses refus
     * attendent alors la création.
     */
    @Override
    public RegleDeCreation<CreationLigneBudgetaireCircuit> regle() {
        return regleLigne.pour(LigneBudgetaireCreateurCircuit::entree)
                .sansRefusSi(f -> !exerciceRepository.existsById(f.exerciceId())
                        || !structureRepository.existsById(f.structureId())
                        || !elementRepository.existsById(f.elementId())
                        || !natureRepository.existsById(f.natureId())
                        || (f.sourceId() != null && !sourceRepository.existsById(f.sourceId())));
    }

    @Override
    public String creer(CreationLigneBudgetaireCircuit f, ContexteCreation contexte) {
        return ligneBudgetaireAdapter.creerDepuisCircuit(entree(f), contexte.makerId(), contexte.checkerId()).toString();
    }

    private static CreerLigneInput entree(CreationLigneBudgetaireCircuit f) {
        return new CreerLigneInput(f.exerciceId(), f.structureId(), f.elementId(), f.natureId(), f.sourceId(),
                f.creditInitial());
    }
}
