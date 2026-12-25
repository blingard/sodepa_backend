package com.sodepa.erp.tresorerie.regies.infrastructure.adapter.circuit;

import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.tresorerie.regies.application.RegiesTresorerieService;
import com.sodepa.erp.tresorerie.regies.infrastructure.repo.TresorerieRegieRepository;
import com.sodepa.erp.tresorerie.regies.presentation.requests.CreerDemandeApprovisionnementRequest;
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
import com.sodepa.erp.workflow.application.creation.LibelleChamp;

/**
 * Demande d'approvisionnement de régie par une étape de circuit : elle naît en
 * attente des signatures du DAF puis du DG, comme dans le module.
 */
@Component
@RequiredArgsConstructor
public class RegieApprovisionnementCreateurCircuit
        implements CreateurEntite<RegieApprovisionnementCreateurCircuit.CreationApprovisionnementRegieCircuit> {

    public record CreationApprovisionnementRegieCircuit(
            @NotNull UUID regieId,
            @NotNull @DecimalMin("1") BigDecimal montantDemandeFcfa,
            @NotBlank @Size(max = 255) String motifReapprovisionnement,
            String etatJustificatifsDepenses,
            @LibelleChamp("Montant des justificatifs validés") BigDecimal montantJustificatifsValides
    ) {
    }

    private final RegiesTresorerieService regiesService;
    private final TresorerieRegieRepository regieRepository;
    private final com.sodepa.erp.tresorerie.regies.infrastructure.adapter.regles.RegleCreationApprovisionnementRegie regleApprovisionnement;

    @Override
    public String type() {
        return "REGIE_APPROVISIONNEMENT";
    }

    @Override
    public Class<CreationApprovisionnementRegieCircuit> formulaire() {
        return CreationApprovisionnementRegieCircuit.class;
    }

    @Override
    public Map<String, ReferenceCible> references() {
        return Map.of(
                "regieId", ReferenceCible.parId(RegieReferencesCircuit.TYPE));
    }

    /**
     * Règles du module : la régie peut naître dans le même circuit, inconnue
     * elle n'est pas contrôlée ici (elle l'est à la création réelle) ; connue,
     * elle est active, son plafond respecté, sans demande en attente de signatures.
     */
    @Override
    public com.sodepa.erp.share.doublons.RegleDeCreation<CreationApprovisionnementRegieCircuit> regle() {
        return regleApprovisionnement.pour(f -> requete(f, regieRepository.existsById(f.regieId()) ? f.regieId() : null));
    }

    @Override
    public String creer(CreationApprovisionnementRegieCircuit f, ContexteCreation contexte) {
        return regiesService.creerApprovisionnementDepuisCircuit(requete(f, f.regieId())).toString();
    }

    private static CreerDemandeApprovisionnementRequest requete(CreationApprovisionnementRegieCircuit f, UUID regieId) {
        return CreerDemandeApprovisionnementRequest.builder()
                .regieId(regieId)
                .montantDemandeFcfa(f.montantDemandeFcfa())
                .motifReapprovisionnement(f.motifReapprovisionnement().trim())
                .etatJustificatifsDepenses(f.etatJustificatifsDepenses())
                .montantJustificatifsValides(f.montantJustificatifsValides())
                .build();
    }
}
