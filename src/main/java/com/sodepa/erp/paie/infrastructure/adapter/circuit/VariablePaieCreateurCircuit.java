package com.sodepa.erp.paie.infrastructure.adapter.circuit;

import com.sodepa.erp.paie.application.PaieService;
import com.sodepa.erp.paie.infrastructure.adapter.regles.RegleCreationVariablePaie;
import com.sodepa.erp.paie.infrastructure.repo.PeriodePaieRepository;
import com.sodepa.erp.paie.presentation.requests.AjouterVariablePaieRequest;
import com.sodepa.erp.rh.infrastructure.adapter.circuit.EmployeReferencesCircuit;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

/** Saisie d'une variable de paie (prime, heures supplémentaires, retenue) par une étape de circuit. */
@Component
@RequiredArgsConstructor
public class VariablePaieCreateurCircuit
        implements CreateurEntite<VariablePaieCreateurCircuit.CreationVariablePaieCircuit> {

    public record CreationVariablePaieCircuit(
            @NotNull UUID periodeId,
            @NotNull UUID employeId,
            @NotBlank @Size(max = 30) String codeRubrique,
            @Size(max = 150) String libelle,
            @NotNull @DecimalMin("0") BigDecimal montant,
            BigDecimal quantite,
            @Size(max = 255) String commentaire
    ) {
    }

    private final PaieService paieService;
    private final PeriodePaieRepository periodePaieRepository;
    private final EmployeRepository employeRepository;
    private final RegleCreationVariablePaie regleVariable;

    @Override
    public String type() {
        return "PAIE_VARIABLE";
    }

    @Override
    public Class<CreationVariablePaieCircuit> formulaire() {
        return CreationVariablePaieCircuit.class;
    }

    @Override
    public Map<String, ReferenceCible> references() {
        return Map.of(
                "periodeId", ReferenceCible.parId(PeriodePaieReferencesCircuit.TYPE),
                "employeId", ReferenceCible.parId(EmployeReferencesCircuit.TYPE));
    }

    /**
     * Même contrôle que l'API : période encore ouverte (elle a pu être validée
     * ou clôturée depuis la saisie), employé connu, même rubrique déjà saisie.
     * Période et employé peuvent naître dans le même circuit.
     */
    @Override
    public RegleDeCreation<CreationVariablePaieCircuit> regle() {
        return regleVariable.pour(f -> new RegleCreationVariablePaie.Saisie(
                periodePaieRepository.existsById(f.periodeId()) ? f.periodeId() : null,
                requete(f, employeRepository.existsById(f.employeId()) ? f.employeId() : null)));
    }

    @Override
    public String creer(CreationVariablePaieCircuit f, ContexteCreation contexte) {
        return paieService.ajouterVariableDepuisCircuit(f.periodeId(), requete(f, f.employeId())).toString();
    }

    private static AjouterVariablePaieRequest requete(CreationVariablePaieCircuit f, UUID employeId) {
        return AjouterVariablePaieRequest.builder()
                .employeId(employeId)
                .codeRubrique(f.codeRubrique())
                .libelle(f.libelle())
                .montant(f.montant())
                .quantite(f.quantite())
                .commentaire(f.commentaire())
                .build();
    }
}
