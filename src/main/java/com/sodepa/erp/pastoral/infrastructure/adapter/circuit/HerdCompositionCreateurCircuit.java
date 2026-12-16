package com.sodepa.erp.pastoral.infrastructure.adapter.circuit;

import com.sodepa.erp.pastoral.application.CheptelService;
import com.sodepa.erp.pastoral.infrastructure.repo.PastoralRanchRepository;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

/**
 * Composition du troupeau d'un ranch par une étape de circuit : les effectifs
 * sont comptés par le module à l'approbation finale.
 */
@Component
@RequiredArgsConstructor
public class HerdCompositionCreateurCircuit
        implements CreateurEntite<HerdCompositionCreateurCircuit.CreationHerdCompositionCircuit> {

    public record CreationHerdCompositionCircuit(
            @NotNull UUID ranchId,
            @NotNull @Min(2000) @Max(2100) Integer anneeExercice
    ) {
    }

    private final CheptelService cheptelService;
    private final PastoralRanchRepository ranchRepository;

    @Override
    public String type() {
        return "HERD_COMPOSITION";
    }

    @Override
    public Class<CreationHerdCompositionCircuit> formulaire() {
        return CreationHerdCompositionCircuit.class;
    }

    @Override
    public Map<String, ReferenceCible> references() {
        return Map.of(
                "ranchId", ReferenceCible.parId(RanchReferencesCircuit.TYPE));
    }

    /** Le ranch peut naître dans le même circuit ; connu, il doit être actif. */
    @Override
    public void verifier(CreationHerdCompositionCircuit f) {
        ranchRepository.findById(f.ranchId()).ifPresent(ranch -> {
            if (!ranch.isActif()) {
                throw new ConflitMetierException("RANCH_INACTIF", "Le ranch " + ranch.getNom() + " est inactif.");
            }
        });
    }

    @Override
    public String creer(CreationHerdCompositionCircuit f, ContexteCreation contexte) {
        return cheptelService.genererHerdCompositionDepuisCircuit(f.ranchId(), f.anneeExercice()).toString();
    }
}
