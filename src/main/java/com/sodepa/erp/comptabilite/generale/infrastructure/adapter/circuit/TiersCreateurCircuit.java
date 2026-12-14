package com.sodepa.erp.comptabilite.generale.infrastructure.adapter.circuit;

import com.sodepa.erp.comptabilite.generale.application.inputs.CreateTiersInput;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.TiersAdapter;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.CompteRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.TiersRepository;
import com.sodepa.erp.comptabilite.generale.presentation.requests.CreateTiersRequest;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Création d'un tiers par une étape de circuit : le formulaire est celui de
 * l'API, la création celle d'une demande acceptée.
 */
@Component
@RequiredArgsConstructor
public class TiersCreateurCircuit implements CreateurEntite<CreateTiersRequest> {

    public static final String TYPE = "TIERS";

    /** Le compte collectif se choisit dans le plan comptable, par son code. */
    public static final Map<String, ReferenceCible> REFERENCES = Map.of(
            "compteCollectifCode", ReferenceCible.parCode(ComptesReferencesCircuit.TYPE));

    private final TiersRepository tiersRepository;
    private final CompteRepository compteRepository;
    private final TiersAdapter tiersAdapter;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public Class<CreateTiersRequest> formulaire() {
        return CreateTiersRequest.class;
    }

    @Override
    public Map<String, ReferenceCible> references() {
        return REFERENCES;
    }

    /**
     * Mêmes contrôles qu'à la soumission (code libre, compte au plan), plus
     * les coordonnées que la table des tiers exige.
     */
    @Override
    public void verifier(CreateTiersRequest f) {
        if (tiersRepository.findByCode(f.code()).isPresent()) {
            throw new RequeteInvalideException("TIERS_CODE_EXISTANT",
                    "Le code tiers « " + f.code() + " » est déjà utilisé.");
        }
        if (f.compteCollectifCode() != null && !compteRepository.existsByCode(f.compteCollectifCode())) {
            throw new RequeteInvalideException("COMPTE_INTROUVABLE",
                    "Le compte « " + f.compteCollectifCode() + " » n'existe pas dans le plan comptable.");
        }
        if (vide(f.adresse()) || vide(f.telephone()) || vide(f.email())) {
            throw new RequeteInvalideException("TIERS_COORDONNEES_MANQUANTES",
                    "Renseignez l'adresse, le téléphone et l'e-mail du tiers : ils sont exigés pour l'enregistrer.");
        }
    }

    @Override
    public String creer(CreateTiersRequest f, ContexteCreation contexte) {
        CreateTiersInput input = new CreateTiersInput(f.code(), f.raisonSociale(), f.adresse(), f.telephone(),
                f.email(), f.typeTiers(), f.compteCollectifCode());
        return tiersAdapter.creerDepuisCircuit(input, contexte.makerId()).toString();
    }

    private static boolean vide(String valeur) {
        return valeur == null || valeur.isBlank();
    }
}
