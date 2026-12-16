package com.sodepa.erp.budgetaire.source.infrastructure.adapter.circuit;

import com.sodepa.erp.budgetaire.source.application.inputs.CreerSourceInput;
import com.sodepa.erp.budgetaire.source.infrastructure.adapter.SourceFinancementAdapter;
import com.sodepa.erp.budgetaire.source.infrastructure.entities.TypeSourceFinancement;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Création d'une source de financement par une étape de circuit ; un partenaire nomme son bailleur. */
@Component
@RequiredArgsConstructor
public class SourceFinancementCreateurCircuit
        implements CreateurEntite<SourceFinancementCreateurCircuit.CreationSourceFinancementCircuit> {

    public record CreationSourceFinancementCircuit(
            @NotBlank @Size(max = 30) String code,
            @NotBlank @Size(max = 255) String libelle,
            @NotNull TypeSourceFinancement typeSource,
            @Size(max = 255) String bailleur
    ) {
    }

    private final SourceFinancementAdapter sourceFinancementAdapter;

    @Override
    public String type() {
        return "BUDGET_SOURCE_FINANCEMENT";
    }

    @Override
    public Class<CreationSourceFinancementCircuit> formulaire() {
        return CreationSourceFinancementCircuit.class;
    }

    @Override
    public void verifier(CreationSourceFinancementCircuit f) {
        sourceFinancementAdapter.controlerCreation(entree(f));
    }

    @Override
    public String creer(CreationSourceFinancementCircuit f, ContexteCreation contexte) {
        return sourceFinancementAdapter.creerDepuisCircuit(entree(f), contexte.makerId(), contexte.checkerId()).toString();
    }

    private static CreerSourceInput entree(CreationSourceFinancementCircuit f) {
        return new CreerSourceInput(f.code(), f.libelle(), f.typeSource(), f.bailleur());
    }
}
