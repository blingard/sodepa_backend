package com.sodepa.erp.budgetaire.nature.infrastructure.adapter.circuit;

import com.sodepa.erp.budgetaire.nature.application.inputs.CreerNatureInput;
import com.sodepa.erp.budgetaire.nature.infrastructure.adapter.NatureBudgetaireAdapter;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.circuit.ComptesReferencesCircuit;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.CompteRepository;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Création d'une nature budgétaire par une étape de circuit : le compte,
 * désigné par son code, doit convenir à la section et au sens choisis.
 */
@Component
@RequiredArgsConstructor
public class NatureBudgetaireCreateurCircuit
        implements CreateurEntite<NatureBudgetaireCreateurCircuit.CreationNatureBudgetaireCircuit> {

    public record CreationNatureBudgetaireCircuit(
            @NotBlank @Size(max = 30) String code,
            @NotBlank @Size(max = 255) String libelle,
            @NotNull SectionBudgetaire section,
            @NotNull SensBudgetaire sens,
            @NotBlank String compteCode
    ) {
    }

    private final NatureBudgetaireAdapter natureBudgetaireAdapter;
    private final CompteRepository compteRepository;

    @Override
    public String type() {
        return "BUDGET_NATURE";
    }

    @Override
    public Class<CreationNatureBudgetaireCircuit> formulaire() {
        return CreationNatureBudgetaireCircuit.class;
    }

    @Override
    public Map<String, ReferenceCible> references() {
        return Map.of(
                "compteCode", ReferenceCible.parCode(ComptesReferencesCircuit.TYPE));
    }

    /** Une référence peut naître dans le même circuit : les règles sont alors celles de la création. */
    @Override
    public void verifier(CreationNatureBudgetaireCircuit f) {
        if (!compteRepository.existsByCode(f.compteCode().trim())) {
            return;
        }
        natureBudgetaireAdapter.controlerCreation(entree(f));
    }

    @Override
    public String creer(CreationNatureBudgetaireCircuit f, ContexteCreation contexte) {
        return natureBudgetaireAdapter.creerDepuisCircuit(entree(f), contexte.makerId(), contexte.checkerId()).toString();
    }

    private static CreerNatureInput entree(CreationNatureBudgetaireCircuit f) {
        return new CreerNatureInput(f.code(), f.libelle(), f.section(), f.sens(), f.compteCode().trim());
    }
}
