package com.sodepa.erp.comptabilite.generale.infrastructure.adapter.circuit;

import com.sodepa.erp.comptabilite.generale.application.inputs.CreateImmoInput;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.ImmobilisationAdapter;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.regles.RegleCreationImmobilisation;
import com.sodepa.erp.comptabilite.generale.presentation.requests.CreateImmoRequest;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * Création d'une immobilisation par une étape de circuit : le formulaire est
 * celui de l'API, la création celle d'une demande acceptée.
 */
@Component
@RequiredArgsConstructor
public class ImmobilisationCreateurCircuit implements CreateurEntite<CreateImmoRequest> {

    public static final String TYPE = "IMMOBILISATION";

    private final RegleCreationImmobilisation regleImmobilisation;
    private final ImmobilisationAdapter immobilisationAdapter;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public Class<CreateImmoRequest> formulaire() {
        return CreateImmoRequest.class;
    }

    /** Même contrôle qu'à la soumission : code libre. */
    /** Le motif de doublon passe par la saisie du circuit, pas par un champ du formulaire. */
    @Override
    public Set<String> champsIgnores() {
        return Set.of("motifDoublon");
    }

    /** Même contrôle que l'API : dates, valeurs, bien de même désignation acquis le même jour. */
    @Override
    public RegleDeCreation<CreateImmoRequest> regle() {
        return regleImmobilisation.pour(ImmobilisationCreateurCircuit::enEntree);
    }

    @Override
    public String creer(CreateImmoRequest f, ContexteCreation contexte) {
        return immobilisationAdapter.creerDepuisCircuit(enEntree(f), contexte.makerId()).toString();
    }

    private static CreateImmoInput enEntree(CreateImmoRequest f) {
        return new CreateImmoInput(f.designation(), f.valeurOrigine(), f.dateAcquisition(), f.dateMiseEnService(),
                f.modeAmortissement(), f.dureeUtile(), f.valeurResiduelle(), null);
    }
}
