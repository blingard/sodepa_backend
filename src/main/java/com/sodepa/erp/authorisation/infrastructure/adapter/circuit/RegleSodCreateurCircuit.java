package com.sodepa.erp.authorisation.infrastructure.adapter.circuit;

import com.sodepa.erp.authorisation.application.IamGouvernanceService;
import com.sodepa.erp.authorisation.infrastructure.entities.RegleSodEntity;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Création d'une règle de séparation des tâches par une étape de circuit ; un code existant est refusé. */
@Component
@RequiredArgsConstructor
public class RegleSodCreateurCircuit
        implements CreateurEntite<RegleSodCreateurCircuit.CreationRegleSodCircuit> {

    public enum TypeIncompatibiliteSod {
        PERMISSION_VS_PERMISSION,
        PROFIL_VS_PROFIL
    }

    public record CreationRegleSodCircuit(
            @NotBlank @Size(max = 50) String codeRegle,
            @NotBlank @Size(max = 200) String libelle,
            @NotNull TypeIncompatibiliteSod typeIncompatibilite,
            @NotBlank @Size(max = 100) String elementA,
            @NotBlank @Size(max = 100) String elementB,
            @NotBlank @Size(max = 30) String regleGestionRef,
            @Size(max = 300) String risqueMetier,
            Boolean bloquant
    ) {
    }

    private final IamGouvernanceService iamGouvernanceService;

    @Override
    public String type() {
        return "REGLE_SOD";
    }

    @Override
    public Class<CreationRegleSodCircuit> formulaire() {
        return CreationRegleSodCircuit.class;
    }

    @Override
    public void verifier(CreationRegleSodCircuit f) {
        iamGouvernanceService.controlerNouvelleRegleSod(regle(f));
    }

    @Override
    public String creer(CreationRegleSodCircuit f, ContexteCreation contexte) {
        return iamGouvernanceService.creerRegleSodDepuisCircuit(regle(f)).getId().toString();
    }

    /** Une règle est bloquante sauf mention contraire. */
    private static RegleSodEntity regle(CreationRegleSodCircuit f) {
        return RegleSodEntity.builder()
                .codeRegle(f.codeRegle())
                .libelle(f.libelle())
                .typeIncompatibilite(f.typeIncompatibilite().name())
                .elementA(f.elementA())
                .elementB(f.elementB())
                .regleGestionRef(f.regleGestionRef().trim())
                .risqueMetier(f.risqueMetier())
                .bloquant(f.bloquant() == null || f.bloquant())
                .build();
    }
}
