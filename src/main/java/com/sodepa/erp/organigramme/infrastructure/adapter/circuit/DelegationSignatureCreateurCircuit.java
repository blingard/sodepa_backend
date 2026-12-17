package com.sodepa.erp.organigramme.infrastructure.adapter.circuit;

import com.sodepa.erp.organigramme.infrastructure.adapter.regles.RegleCreationDelegation;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.organigramme.application.inputs.CreerDelegationInput;
import com.sodepa.erp.organigramme.infrastructure.adapter.OrganigrammeAdapter;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeDelegation;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.user.infrastructure.adapter.circuit.UtilisateurReferencesCircuit;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

/**
 * Délégation de signature par une étape de circuit : totale et sans plafond,
 * entre deux employés, comme l'exige le module. Le dernier jour est compris.
 */
@Component
@RequiredArgsConstructor
public class DelegationSignatureCreateurCircuit
        implements CreateurEntite<DelegationSignatureCreateurCircuit.CreationDelegationCircuit> {

    public record CreationDelegationCircuit(
            @NotNull UUID delegantId,
            @NotNull UUID delegataireId,
            @NotNull LocalDate dateDebut,
            @NotNull LocalDate dateFin
    ) {
    }

    private final OrganigrammeAdapter organigrammeAdapter;
    private final RegleCreationDelegation regleDelegation;
    private final UserRepository userRepository;

    @Override
    public String type() {
        return "DELEGATION_SIGNATURE";
    }

    @Override
    public Class<CreationDelegationCircuit> formulaire() {
        return CreationDelegationCircuit.class;
    }

    @Override
    public Map<String, ReferenceCible> references() {
        return Map.of(
                "delegantId", ReferenceCible.parId(UtilisateurReferencesCircuit.TYPE),
                "delegataireId", ReferenceCible.parId(UtilisateurReferencesCircuit.TYPE));
    }

    /**
     * Même contrôle que l'API : deux employés distincts, fin après le début,
     * délégation en cours entre les mêmes comptes. Les comptes peuvent naître
     * dans le même circuit : leurs refus attendent alors la création.
     */
    @Override
    public RegleDeCreation<CreationDelegationCircuit> regle() {
        return regleDelegation.pour(DelegationSignatureCreateurCircuit::entree)
                .sansRefusSi(f -> !userRepository.existsById(f.delegantId()) || !userRepository.existsById(f.delegataireId()));
    }

    @Override
    public String creer(CreationDelegationCircuit f, ContexteCreation contexte) {
        return organigrammeAdapter.creerDelegationDepuisCircuit(entree(f)).toString();
    }

    private static CreerDelegationInput entree(CreationDelegationCircuit f) {
        return new CreerDelegationInput(f.delegantId(), f.delegataireId(), TypeDelegation.TOTALE, null,
                f.dateDebut().atStartOfDay(ZoneOffset.UTC).toInstant(),
                f.dateFin().atTime(23, 59, 59).toInstant(ZoneOffset.UTC), null);
    }
}
