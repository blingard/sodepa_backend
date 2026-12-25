package com.sodepa.erp.organigramme.infrastructure.adapter.circuit;

import com.sodepa.erp.organigramme.infrastructure.adapter.regles.RegleCreationUnite;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import com.sodepa.erp.share.doublons.RegleDeCreation;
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

/**
 * Création d'une unité par une étape de circuit ; son code ({@code UO-AAAA-NNNN})
 * et sa place dans l'arbre sont calculés par le module à la création.
 */
@Component
@RequiredArgsConstructor
public class UniteOrganisationnelleCreateurCircuit
        implements CreateurEntite<UniteOrganisationnelleCreateurCircuit.CreationUniteCircuit> {

    public record CreationUniteCircuit(
            @NotBlank @Size(max = 150) String intitule,
            @NotNull TypeUniteOrganisationnelle typeUnite,
            UUID parentId,
            @Size(max = 100) String localisation
    ) {
    }

    private final OrganigrammeAdapter organigrammeAdapter;
    private final RegleCreationUnite regleUnite;
    private final UniteOrganisationnelleRepository uniteRepository;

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

    /**
     * Même contrôle que l'API : unité parente existante, unité de même intitulé
     * sous le même parent. L'unité parente peut naître dans le même circuit :
     * ses refus attendent alors la création.
     */
    @Override
    public RegleDeCreation<CreationUniteCircuit> regle() {
        return regleUnite.pour(UniteOrganisationnelleCreateurCircuit::entree)
                .sansRefusSi(f -> f.parentId() != null && !uniteRepository.existsById(f.parentId()));
    }

    @Override
    public String creer(CreationUniteCircuit f, ContexteCreation contexte) {
        return organigrammeAdapter.creerUniteDepuisCircuit(entree(f)).toString();
    }

    private static CreerUniteInput entree(CreationUniteCircuit f) {
        return new CreerUniteInput(f.intitule().trim(), f.typeUnite(), null,
                f.parentId(), f.localisation(), LocalDate.now(), null);
    }
}
