package com.sodepa.erp.organigramme.infrastructure.adapter.circuit;

import com.sodepa.erp.rh.infrastructure.adapter.regles.RegleCreationDerogation;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.organigramme.presentation.requests.AccorderDerogationRequest;
import com.sodepa.erp.rh.application.RhService;
import com.sodepa.erp.user.infrastructure.adapter.circuit.UtilisateurReferencesCircuit;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

/**
 * Octroi d'une dérogation temporaire de permission par une étape de circuit :
 * les règles sont celles du module (comptes racines refusés). Le dernier jour
 * est compris.
 */
@Component
@RequiredArgsConstructor
public class DerogationPermissionCreateurCircuit
        implements CreateurEntite<DerogationPermissionCreateurCircuit.CreationDerogationPermissionCircuit> {

    public record CreationDerogationPermissionCircuit(
            @NotNull UUID utilisateurId,
            @NotNull Permissions permission,
            @NotNull LocalDate dateDebut,
            @NotNull LocalDate dateFin,
            @NotBlank String motif,
            @Size(max = 150) String referenceDecision
    ) {
    }

    private final RhService rhService;
    private final UserRepository userRepository;
    private final RegleCreationDerogation regleDerogation;

    @Override
    public String type() {
        return "DEROGATION_PERMISSION";
    }

    @Override
    public Class<CreationDerogationPermissionCircuit> formulaire() {
        return CreationDerogationPermissionCircuit.class;
    }

    @Override
    public Map<String, ReferenceCible> references() {
        return Map.of(
                "utilisateurId", ReferenceCible.parId(UtilisateurReferencesCircuit.TYPE));
    }

    /**
     * Même contrôle que l'API : période, bénéficiaire, dérogation en cours de
     * la même permission. Le compte peut naître dans le même circuit : ses
     * refus attendent alors la création.
     */
    @Override
    public RegleDeCreation<CreationDerogationPermissionCircuit> regle() {
        return regleDerogation.pour(DerogationPermissionCreateurCircuit::requete)
                .sansRefusSi(f -> !userRepository.existsById(f.utilisateurId()));
    }

    @Override
    public String creer(CreationDerogationPermissionCircuit f, ContexteCreation contexte) {
        return rhService.accorderDerogationDepuisCircuit(requete(f), contexte.makerId()).toString();
    }

    private static AccorderDerogationRequest requete(CreationDerogationPermissionCircuit f) {
        return AccorderDerogationRequest.builder()
                .utilisateurId(f.utilisateurId())
                .permission(f.permission())
                .dateDebut(f.dateDebut().atStartOfDay(ZoneOffset.UTC).toInstant())
                .dateFin(f.dateFin().atTime(23, 59, 59).toInstant(ZoneOffset.UTC))
                .motif(f.motif().trim())
                .referenceDecision(f.referenceDecision())
                .build();
    }
}
