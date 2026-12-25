package com.sodepa.erp.organigramme.infrastructure.adapter.circuit;

import com.sodepa.erp.organigramme.infrastructure.adapter.regles.RegleCreationPoste;
import com.sodepa.erp.share.doublons.RegleDeCreation;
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

    /**
     * Habilitations : collection, et sujet d'un autre circuit. Motif d'un
     * doublon : l'étape de circuit porte le sien.
     */
    public static final Set<String> CHAMPS_IGNORES = Set.of("permissions", "motifDoublon");

    private final PosteRepository posteRepository;
    private final UniteOrganisationnelleRepository uniteRepository;
    private final OrganigrammeAdapter organigrammeAdapter;
    private final RegleCreationPoste reglePoste;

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
     * Même contrôle que l'API : unité existante et active, poste N+1 existant
     * et non supprimé, poste de même intitulé dans la même unité. Le code
     * ({@code PST-AAAA-NNNN}) est attribué à la création. Unité ou poste N+1
     * peuvent naître dans le même circuit : leurs refus attendent alors la création.
     */
    @Override
    public RegleDeCreation<CreerPosteRequest> regle() {
        return reglePoste.pour(CreerPosteRequest::toInput)
                .sansRefusSi(f -> (f.uniteOrganisationnelleId() != null && !uniteRepository.existsById(f.uniteOrganisationnelleId()))
                        || (f.posteSuperieurId() != null && !posteRepository.existsById(f.posteSuperieurId())));
    }

    @Override
    public String creer(CreerPosteRequest f, ContexteCreation contexte) {
        return organigrammeAdapter.creerPosteDepuisCircuit(f.toInput()).toString();
    }
}
