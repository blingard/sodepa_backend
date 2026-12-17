package com.sodepa.erp.authorisation.infrastructure.adapter.circuit;

import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationProfilFonctionnel;
import com.sodepa.erp.authorisation.presentation.requests.DemandeProfilFonctionnelRequest;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import java.util.Set;
import com.sodepa.erp.authorisation.application.IamGouvernanceService;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.HashSet;

/**
 * Création d'un profil fonctionnel par une étape de circuit ; un code existant
 * est refusé. Le profil naît sans permission : elles se choisissent ensuite
 * dans l'écran des profils, sous leur propre validation.
 */
@Component
@RequiredArgsConstructor
public class ProfilFonctionnelCreateurCircuit
        implements CreateurEntite<ProfilFonctionnelCreateurCircuit.CreationProfilFonctionnelCircuit> {

    public record CreationProfilFonctionnelCircuit(
            @NotBlank @Size(max = 180) String libelle,
            @Size(max = 400) String description,
            BigDecimal plafondEngagementFcfa,
            Boolean mfaRequis
    ) {
    }

    private final IamGouvernanceService iamGouvernanceService;
    private final RegleCreationProfilFonctionnel regleProfilFonctionnel;

    @Override
    public String type() {
        return "PROFIL_FONCTIONNEL";
    }

    @Override
    public Class<CreationProfilFonctionnelCircuit> formulaire() {
        return CreationProfilFonctionnelCircuit.class;
    }

    /**
     * Même contrôle que l'API : libellé, profil de même libellé. Le code
     * ({@code PF-AAAA-NNNN}) est attribué à la création.
     */
    @Override
    public RegleDeCreation<CreationProfilFonctionnelCircuit> regle() {
        return regleProfilFonctionnel.pour((CreationProfilFonctionnelCircuit f) -> new DemandeProfilFonctionnelRequest(
                null, f.libelle(), f.description(), f.plafondEngagementFcfa(), Boolean.TRUE.equals(f.mfaRequis()),
                Set.of(), null));
    }

    @Override
    public String creer(CreationProfilFonctionnelCircuit f, ContexteCreation contexte) {
        return iamGouvernanceService.creerProfilDepuisCircuit(profil(f)).getId().toString();
    }

    private static ProfilFonctionnelEntity profil(CreationProfilFonctionnelCircuit f) {
        return ProfilFonctionnelEntity.builder()
                .libelle(f.libelle())
                .description(f.description())
                .plafondEngagementFcfa(f.plafondEngagementFcfa())
                .mfaRequis(Boolean.TRUE.equals(f.mfaRequis()))
                .permissions(new HashSet<>())
                .build();
    }
}
