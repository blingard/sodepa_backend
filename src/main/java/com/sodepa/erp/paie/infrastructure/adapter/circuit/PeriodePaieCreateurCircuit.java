package com.sodepa.erp.paie.infrastructure.adapter.circuit;

import com.sodepa.erp.paie.application.PaieService;
import com.sodepa.erp.paie.presentation.requests.CreerPeriodePaieRequest;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Ouverture d'une période de paie par une étape de circuit. */
@Component
@RequiredArgsConstructor
public class PeriodePaieCreateurCircuit
        implements CreateurEntite<PeriodePaieCreateurCircuit.CreationPeriodePaieCircuit> {

    public record CreationPeriodePaieCircuit(
            @NotNull @Min(1) @Max(12) Integer mois,
            @NotNull @Min(2020) @Max(2100) Integer annee
    ) {
    }

    private final PaieService paieService;

    @Override
    public String type() {
        return "PAIE_PERIODE";
    }

    @Override
    public Class<CreationPeriodePaieCircuit> formulaire() {
        return CreationPeriodePaieCircuit.class;
    }

    @Override
    public void verifier(CreationPeriodePaieCircuit f) {
        paieService.controlerPeriode(requete(f));
    }

    @Override
    public String creer(CreationPeriodePaieCircuit f, ContexteCreation contexte) {
        return paieService.creerPeriodeDepuisCircuit(requete(f)).toString();
    }

    private static CreerPeriodePaieRequest requete(CreationPeriodePaieCircuit f) {
        return new CreerPeriodePaieRequest(f.annee(), f.mois());
    }
}
