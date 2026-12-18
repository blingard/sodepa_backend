package com.sodepa.erp.authorisation.infrastructure.adapter.circuit;

import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationRegleSod;
import com.sodepa.erp.authorisation.presentation.requests.DemandeRegleSodRequest;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.authorisation.application.IamGouvernanceService;
import com.sodepa.erp.authorisation.infrastructure.entities.RegleSodEntity;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import com.sodepa.erp.workflow.application.creation.LibelleChamp;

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
            @NotBlank @Size(max = 200) String libelle,
            @NotNull TypeIncompatibiliteSod typeIncompatibilite,
            @LibelleChamp("Élément A") @NotBlank @Size(max = 100) String elementA,
            @LibelleChamp("Élément B") @NotBlank @Size(max = 100) String elementB,
            @NotBlank @Size(max = 30) String regleGestionRef,
            @Size(max = 300) String risqueMetier,
            Boolean bloquant
    ) {
    }

    private final IamGouvernanceService iamGouvernanceService;
    private final RegleCreationRegleSod regleRegleSod;

    @Override
    public String type() {
        return "REGLE_SOD";
    }

    @Override
    public Class<CreationRegleSodCircuit> formulaire() {
        return CreationRegleSodCircuit.class;
    }

    /**
     * Même contrôle que l'API : libellé, type, deux éléments distincts, règle
     * de même type sur les mêmes éléments. Le code ({@code RS-AAAA-NNNN}) est
     * attribué à la création.
     */
    @Override
    public RegleDeCreation<CreationRegleSodCircuit> regle() {
        return regleRegleSod.pour((CreationRegleSodCircuit f) -> new DemandeRegleSodRequest(null, f.libelle(),
                f.typeIncompatibilite().name(), f.elementA(), f.elementB(), f.regleGestionRef(), f.risqueMetier(),
                f.bloquant() == null || f.bloquant(), null));
    }

    @Override
    public String creer(CreationRegleSodCircuit f, ContexteCreation contexte) {
        return iamGouvernanceService.creerRegleSodDepuisCircuit(regle(f)).getId().toString();
    }

    /** Une règle est bloquante sauf mention contraire. */
    private static RegleSodEntity regle(CreationRegleSodCircuit f) {
        return RegleSodEntity.builder()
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
