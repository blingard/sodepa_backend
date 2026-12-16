package com.sodepa.erp.pastoral.infrastructure.adapter.circuit;

import com.sodepa.erp.pastoral.application.CheptelService;
import com.sodepa.erp.pastoral.infrastructure.entities.RaceBovine;
import com.sodepa.erp.pastoral.infrastructure.entities.SexeBovin;
import com.sodepa.erp.pastoral.infrastructure.repo.PastoralRanchRepository;
import com.sodepa.erp.pastoral.presentation.requests.EnregistrerNaissanceRequest;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

/**
 * Enregistrement d'une naissance par une étape de circuit : matricule de boucle,
 * valeur du barème et mouvement de cheptel sont ceux du module.
 */
@Component
@RequiredArgsConstructor
public class BovinCreateurCircuit
        implements CreateurEntite<BovinCreateurCircuit.CreationBovinCircuit> {

    public record CreationBovinCircuit(
            @NotNull UUID ranchId,
            @NotNull SexeBovin sexe,
            RaceBovine race,
            @NotNull LocalDate dateNaissance,
            BigDecimal poidsNaissanceKg,
            @Size(max = 50) String mereBoucle,
            @Size(max = 50) String pereBoucle,
            @Size(max = 255) String observations
    ) {
    }

    private final CheptelService cheptelService;
    private final PastoralRanchRepository ranchRepository;

    @Override
    public String type() {
        return "BOVIN_NAISSANCE";
    }

    @Override
    public Class<CreationBovinCircuit> formulaire() {
        return CreationBovinCircuit.class;
    }

    @Override
    public Map<String, ReferenceCible> references() {
        return Map.of(
                "ranchId", ReferenceCible.parId(RanchReferencesCircuit.TYPE));
    }

    /** Le ranch peut naître dans le même circuit ; connu, il doit être actif. */
    @Override
    public void verifier(CreationBovinCircuit f) {
        ranchRepository.findById(f.ranchId()).ifPresent(ranch -> {
            if (!ranch.isActif()) {
                throw new ConflitMetierException("RANCH_INACTIF", "Le ranch " + ranch.getNom() + " est inactif.");
            }
        });
    }

    @Override
    public String creer(CreationBovinCircuit f, ContexteCreation contexte) {
        return cheptelService.enregistrerNaissanceDepuisCircuit(EnregistrerNaissanceRequest.builder()
                .ranchId(f.ranchId())
                .sexe(f.sexe())
                .race(f.race())
                .dateNaissance(f.dateNaissance())
                .poidsNaissanceKg(f.poidsNaissanceKg())
                .mereBoucle(f.mereBoucle())
                .pereBoucle(f.pereBoucle())
                .observations(f.observations() != null && !f.observations().isBlank() ? f.observations().trim() : null)
                .build()).toString();
    }
}
