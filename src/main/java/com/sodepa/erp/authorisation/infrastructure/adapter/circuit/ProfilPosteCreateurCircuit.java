package com.sodepa.erp.authorisation.infrastructure.adapter.circuit;

import com.sodepa.erp.authorisation.application.inputs.RattachementProfilInput;
import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationProfilPoste;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.authorisation.application.IamGouvernanceService;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilFonctionnelRepository;
import com.sodepa.erp.organigramme.infrastructure.adapter.circuit.PostesReferencesCircuit;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

/**
 * Rattachement d'un profil fonctionnel à un poste par une étape de circuit :
 * séparation des tâches du poste et de ses titulaires, et interdiction de viser
 * son propre poste, sont celles du module.
 */
@Component
@RequiredArgsConstructor
public class ProfilPosteCreateurCircuit
        implements CreateurEntite<ProfilPosteCreateurCircuit.CreationProfilPosteCircuit> {

    public record CreationProfilPosteCircuit(
            @NotNull UUID posteId,
            @NotBlank String codeProfil
    ) {
    }

    private final IamGouvernanceService iamGouvernanceService;
    private final PosteRepository posteRepository;
    private final ProfilFonctionnelRepository profilRepository;
    private final RegleCreationProfilPoste regleProfilPoste;

    @Override
    public String type() {
        return "PROFIL_POSTE";
    }

    @Override
    public Class<CreationProfilPosteCircuit> formulaire() {
        return CreationProfilPosteCircuit.class;
    }

    @Override
    public Map<String, ReferenceCible> references() {
        return Map.of(
                "posteId", ReferenceCible.parId(PostesReferencesCircuit.TYPE),
                "codeProfil", ReferenceCible.parCode(ProfilFonctionnelReferencesCircuit.TYPE));
    }

    /**
     * Même contrôle que l'API, profil déjà rattaché compris (doublon certain).
     * Poste ou profil peuvent naître dans le même circuit : leurs refus
     * attendent alors la création.
     */
    @Override
    public RegleDeCreation<CreationProfilPosteCircuit> regle() {
        return regleProfilPoste.pour((CreationProfilPosteCircuit f) -> new RattachementProfilInput(f.posteId(), f.codeProfil()))
                .sansRefusSi(f -> !posteRepository.existsById(f.posteId())
                        || profilRepository.findByCodeIgnoreCase(f.codeProfil().trim()).isEmpty());
    }

    @Override
    public String creer(CreationProfilPosteCircuit f, ContexteCreation contexte) {
        return iamGouvernanceService.rattacherProfilDepuisCircuit(f.posteId(), f.codeProfil(), contexte.makerId())
                .id().toString();
    }
}
