package com.sodepa.erp.comptabilite.generale.infrastructure.adapter.circuit;

import com.sodepa.erp.comptabilite.generale.application.inputs.CreateImmoInput;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.ImmobilisationAdapter;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.ImmobilisationRepository;
import com.sodepa.erp.comptabilite.generale.presentation.requests.CreateImmoRequest;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Création d'une immobilisation par une étape de circuit : le formulaire est
 * celui de l'API, la création celle d'une demande acceptée.
 */
@Component
@RequiredArgsConstructor
public class ImmobilisationCreateurCircuit implements CreateurEntite<CreateImmoRequest> {

    public static final String TYPE = "IMMOBILISATION";

    private final ImmobilisationRepository immobilisationRepository;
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
    @Override
    public void verifier(CreateImmoRequest f) {
        if (immobilisationRepository.findByCode(f.code()).isPresent()) {
            throw new RequeteInvalideException("IMMOBILISATION_CODE_EXISTANT",
                    "Une immobilisation avec le code « " + f.code() + " » existe déjà.");
        }
    }

    @Override
    public String creer(CreateImmoRequest f, ContexteCreation contexte) {
        CreateImmoInput input = new CreateImmoInput(f.code(), f.designation(), f.valeurOrigine(),
                f.dateAcquisition(), f.dateMiseEnService(), f.modeAmortissement(), f.dureeUtile(),
                f.valeurResiduelle());
        return immobilisationAdapter.creerDepuisCircuit(input, contexte.makerId()).toString();
    }
}
