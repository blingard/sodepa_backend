package com.sodepa.erp.comptabilite.generale.infrastructure.adapter.circuit;

import com.sodepa.erp.comptabilite.generale.application.inputs.CreateTiersInput;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.TiersAdapter;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.regles.RegleCreationTiers;
import com.sodepa.erp.comptabilite.generale.presentation.requests.CreateTiersRequest;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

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

    private final RegleCreationTiers regleTiers;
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
    /** Le motif de doublon passe par la saisie du circuit, pas par un champ du formulaire. */
    @Override
    public Set<String> champsIgnores() {
        return Set.of("motifDoublon");
    }

    /** Même contrôle que l'API : compte collectif, coordonnées, raison sociale. */
    @Override
    public RegleDeCreation<CreateTiersRequest> regle() {
        return regleTiers.pour(TiersCreateurCircuit::enEntree);
    }

    @Override
    public String creer(CreateTiersRequest f, ContexteCreation contexte) {
        return tiersAdapter.creerDepuisCircuit(enEntree(f), contexte.makerId()).toString();
    }

    private static CreateTiersInput enEntree(CreateTiersRequest f) {
        return new CreateTiersInput(f.raisonSociale(), f.adresse(), f.telephone(), f.email(), f.typeTiers(),
                f.compteCollectifCode(), null);
    }
}
