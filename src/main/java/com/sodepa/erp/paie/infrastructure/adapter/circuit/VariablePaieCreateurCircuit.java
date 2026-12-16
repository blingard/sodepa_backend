package com.sodepa.erp.paie.infrastructure.adapter.circuit;

import com.sodepa.erp.paie.application.PaieService;
import com.sodepa.erp.paie.infrastructure.entities.StatutPeriodePaie;
import com.sodepa.erp.paie.infrastructure.repo.PeriodePaieRepository;
import com.sodepa.erp.paie.presentation.requests.AjouterVariablePaieRequest;
import com.sodepa.erp.rh.infrastructure.adapter.circuit.EmployeReferencesCircuit;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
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

    /** Une période validée ou clôturée ne reçoit plus de variable ; elle a pu l'être depuis la saisie. */
    @Override
    public void verifier(CreationVariablePaieCircuit f) {
        periodePaieRepository.findById(f.periodeId()).ifPresent(periode -> {
            if (periode.getStatut() == StatutPeriodePaie.VALIDEE || periode.getStatut() == StatutPeriodePaie.CLOTUREE) {
                throw new ConflitMetierException("PERIODE_PAIE_FERMEE",
                        "La période de paie " + periode.getCode() + " est déjà validée ou clôturée.");
            }
        });
    }

    @Override
    public String creer(CreationVariablePaieCircuit f, ContexteCreation contexte) {
        return paieService.ajouterVariableDepuisCircuit(f.periodeId(), AjouterVariablePaieRequest.builder()
                .employeId(f.employeId())
                .codeRubrique(f.codeRubrique())
                .libelle(f.libelle())
                .montant(f.montant())
                .quantite(f.quantite())
                .commentaire(f.commentaire())
                .build()).toString();
    }
}
