package com.sodepa.erp.comptabilite.generale.infrastructure.adapter.circuit;

import com.sodepa.erp.comptabilite.generale.application.inputs.CreateCompteInput;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.CompteAdapter;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.regles.RegleCreationCompte;
import com.sodepa.erp.comptabilite.generale.presentation.requests.CreateCompteRequest;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Création d'un compte comptable par une étape de circuit : le formulaire est
 * celui de l'API, la création celle d'une demande acceptée.
 */
@Component
@RequiredArgsConstructor
public class CompteCreateurCircuit implements CreateurEntite<CreateCompteRequest> {

    public static final String TYPE = "COMPTE";

    /** Le compte parent se choisit dans le plan comptable, par son code. */
    public static final Map<String, ReferenceCible> REFERENCES = Map.of(
            "parentCode", ReferenceCible.parCode(ComptesReferencesCircuit.TYPE));

    private final RegleCreationCompte regleCompte;
    private final CompteAdapter compteAdapter;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public Class<CreateCompteRequest> formulaire() {
        return CreateCompteRequest.class;
    }

    @Override
    public Map<String, ReferenceCible> references() {
        return REFERENCES;
    }

    /** Code libre, comme à la soumission ; compte parent présent au plan, s'il est donné. */
    /** Même contrôle que l'API : numéro libre, compte parent existant. */
    @Override
    public RegleDeCreation<CreateCompteRequest> regle() {
        return regleCompte.pour(f -> CreateCompteInput.builder().code(f.code()).intitule(f.intitule())
                .parentCode(f.parentCode()).niveau(f.niveau()).build());
    }

    @Override
    public String creer(CreateCompteRequest f, ContexteCreation contexte) {
        CreateCompteInput input = CreateCompteInput.builder()
                .code(f.code())
                .intitule(f.intitule())
                .parentCode(f.parentCode())
                .niveau(f.niveau())
                .typeAnalytique(f.typeAnalytique())
                .nature(f.nature())
                .isAuxiliaire(f.isAuxiliaire())
                .build();
        return compteAdapter.creerDepuisCircuit(input, contexte.makerId()).toString();
    }
}
