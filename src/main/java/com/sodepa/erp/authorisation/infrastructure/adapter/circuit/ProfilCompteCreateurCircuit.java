package com.sodepa.erp.authorisation.infrastructure.adapter.circuit;

import com.sodepa.erp.authorisation.application.inputs.AttributionProfilInput;
import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationProfilCompte;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.authorisation.application.IamGouvernanceService;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilFonctionnelRepository;
import com.sodepa.erp.organigramme.infrastructure.adapter.circuit.UnitesReferencesCircuit;
import com.sodepa.erp.user.infrastructure.adapter.circuit.UtilisateurReferencesCircuit;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

/**
 * Attribution d'un profil fonctionnel à un compte hors employé par une étape de
 * circuit : séparation des tâches, nature du compte et interdiction de se viser
 * soi-même sont celles du module.
 */
@Component
@RequiredArgsConstructor
public class ProfilCompteCreateurCircuit
        implements CreateurEntite<ProfilCompteCreateurCircuit.CreationProfilCompteCircuit> {

    public record CreationProfilCompteCircuit(
            @NotNull UUID utilisateurId,
            @NotBlank String codeProfil,
            UUID uniteOrganisationnelleId,
            @Size(max = 60) String codeMagasinOuSite,
            Integer exerciceAutorise,
            LocalDate dateFin
    ) {
    }

    private final IamGouvernanceService iamGouvernanceService;
    private final UserRepository userRepository;
    private final ProfilFonctionnelRepository profilRepository;
    private final RegleCreationProfilCompte regleProfilCompte;

    @Override
    public String type() {
        return "PROFIL_COMPTE";
    }

    @Override
    public Class<CreationProfilCompteCircuit> formulaire() {
        return CreationProfilCompteCircuit.class;
    }

    @Override
    public Map<String, ReferenceCible> references() {
        return Map.of(
                "utilisateurId", ReferenceCible.parId(UtilisateurReferencesCircuit.TYPE),
                "codeProfil", ReferenceCible.parCode(ProfilFonctionnelReferencesCircuit.TYPE),
                "uniteOrganisationnelleId", ReferenceCible.parId(UnitesReferencesCircuit.TYPE));
    }

    /**
     * Même contrôle que l'API. Compte ou profil peuvent naître dans le même
     * circuit : leurs refus attendent alors la création.
     */
    @Override
    public RegleDeCreation<CreationProfilCompteCircuit> regle() {
        return regleProfilCompte.pour(ProfilCompteCreateurCircuit::entree)
                .sansRefusSi(f -> !userRepository.existsById(f.utilisateurId())
                        || profilRepository.findByCodeIgnoreCase(f.codeProfil().trim()).isEmpty());
    }

    private static AttributionProfilInput entree(CreationProfilCompteCircuit f) {
        return new AttributionProfilInput(f.utilisateurId(), f.codeProfil(), f.uniteOrganisationnelleId(),
                f.codeMagasinOuSite(), f.exerciceAutorise(), f.dateFin());
    }

    @Override
    public String creer(CreationProfilCompteCircuit f, ContexteCreation contexte) {
        return iamGouvernanceService.affecterProfilDepuisCircuit(f.utilisateurId(), f.codeProfil(),
                f.uniteOrganisationnelleId(), f.codeMagasinOuSite(), f.exerciceAutorise(), f.dateFin(),
                contexte.makerId()).getId().toString();
    }
}
