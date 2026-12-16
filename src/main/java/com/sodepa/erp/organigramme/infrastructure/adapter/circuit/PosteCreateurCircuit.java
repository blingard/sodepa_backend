package com.sodepa.erp.organigramme.infrastructure.adapter.circuit;

import com.sodepa.erp.organigramme.infrastructure.adapter.OrganigrammeAdapter;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutPoste;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutUnite;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import com.sodepa.erp.organigramme.presentation.requests.CreerPosteRequest;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

/**
 * Création d'un poste par une étape de circuit : le formulaire est celui de
 * l'API, la création celle d'une demande acceptée.
 *
 * <p>Les habilitations du poste ne se saisissent pas ici : elles relèvent de
 * leur propre circuit (profils de poste). Le poste est créé sans permission.</p>
 */
@Component
@RequiredArgsConstructor
public class PosteCreateurCircuit implements CreateurEntite<CreerPosteRequest> {

    public static final String TYPE = "POSTE";

    /** L'unité de rattachement et le poste N+1 se choisissent par leur identifiant. */
    public static final Map<String, ReferenceCible> REFERENCES = Map.of(
            "uniteOrganisationnelleId", ReferenceCible.parId(UnitesReferencesCircuit.TYPE),
            "posteSuperieurId", ReferenceCible.parId(PostesReferencesCircuit.TYPE));

    /** Habilitations : collection, et sujet d'un autre circuit. */
    public static final Set<String> CHAMPS_IGNORES = Set.of("permissions");

    private final PosteRepository posteRepository;
    private final UniteOrganisationnelleRepository uniteRepository;
    private final OrganigrammeAdapter organigrammeAdapter;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public Class<CreerPosteRequest> formulaire() {
        return CreerPosteRequest.class;
    }

    @Override
    public Map<String, ReferenceCible> references() {
        return REFERENCES;
    }

    @Override
    public Set<String> champsIgnores() {
        return CHAMPS_IGNORES;
    }

    /**
     * Code libre, comme à la soumission ; unité et poste N+1 encore en usage
     * (ni unité inactive, ni poste supprimé).
     */
    @Override
    public void verifier(CreerPosteRequest f) {
        if (posteRepository.existsByCodePoste(f.codePoste())) {
            throw new RequeteInvalideException("POSTE_CODE_EXISTANT",
                    "Le poste avec le code « " + f.codePoste() + " » existe déjà.");
        }
        if (f.uniteOrganisationnelleId() != null) {
            uniteRepository.findById(f.uniteOrganisationnelleId())
                    .filter(u -> u.getStatut() == StatutUnite.INACTIF)
                    .ifPresent(u -> {
                        throw new RequeteInvalideException("UNITE_INACTIVE",
                                "L'unité « " + u.getIntitule() + " » est inactive : rattachez le poste à une unité en activité.");
                    });
        }
        if (f.posteSuperieurId() != null) {
            posteRepository.findById(f.posteSuperieurId())
                    .filter(p -> p.getStatut() == StatutPoste.SUPPRIME)
                    .ifPresent(p -> {
                        throw new RequeteInvalideException("POSTE_SUPERIEUR_SUPPRIME",
                                "Le poste N+1 « " + p.getIntitule() + " » est supprimé.");
                    });
        }
    }

    @Override
    public String creer(CreerPosteRequest f, ContexteCreation contexte) {
        return organigrammeAdapter.creerPosteDepuisCircuit(f.toInput()).toString();
    }
}
