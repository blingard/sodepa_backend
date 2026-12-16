package com.sodepa.erp.organigramme.infrastructure.adapter.circuit;

import com.sodepa.erp.organigramme.application.inputs.CreerUniteInput;
import com.sodepa.erp.organigramme.infrastructure.adapter.OrganigrammeAdapter;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeUniteOrganisationnelle;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

/** Création d'une unité par une étape de circuit ; sa place dans l'arbre est calculée par le module. */
@Component
@RequiredArgsConstructor
public class UniteOrganisationnelleCreateurCircuit
        implements CreateurEntite<UniteOrganisationnelleCreateurCircuit.CreationUniteCircuit> {

    public record CreationUniteCircuit(
            @NotBlank @Size(max = 30) String code,
            @NotBlank @Size(max = 150) String intitule,
            @NotNull TypeUniteOrganisationnelle typeUnite,
            UUID parentId,
            @Size(max = 100) String localisation
    ) {
    }

    private final OrganigrammeAdapter organigrammeAdapter;

    @Override
    public String type() {
        return "UNITE_ORGANISATIONNELLE";
    }

    @Override
    public Class<CreationUniteCircuit> formulaire() {
        return CreationUniteCircuit.class;
    }

    @Override
    public Map<String, ReferenceCible> references() {
        return Map.of(
                "parentId", ReferenceCible.parId(UnitesReferencesCircuit.TYPE));
    }

    @Override
    public void verifier(CreationUniteCircuit f) {
        organigrammeAdapter.controlerUnite(entree(f));
    }

    @Override
    public String creer(CreationUniteCircuit f, ContexteCreation contexte) {
        return organigrammeAdapter.creerUniteDepuisCircuit(entree(f)).toString();
    }

    private static CreerUniteInput entree(CreationUniteCircuit f) {
        return new CreerUniteInput(f.code().trim().toUpperCase(), f.intitule().trim(), f.typeUnite(), null,
                f.parentId(), f.localisation(), LocalDate.now());
    }
}
