package com.sodepa.erp.achats.infrastructure.circuit;

import com.sodepa.erp.achats.application.AchatsService;
import com.sodepa.erp.achats.presentation.requests.CreerFournisseurRequest;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Création d'un fournisseur par une étape de circuit : le formulaire est celui
 * de l'API, le code est attribué et le fournisseur matérialisé comme pour une
 * demande acceptée.
 *
 * <p>La soumission ne fait aucun contrôle métier au-delà des annotations du
 * formulaire : il n'y a rien de plus à vérifier ici.</p>
 */
@Component
@RequiredArgsConstructor
public class FournisseurCreateurCircuit implements CreateurEntite<CreerFournisseurRequest> {

    public static final String TYPE = "FOURNISSEUR";

    private final AchatsService achatsService;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public Class<CreerFournisseurRequest> formulaire() {
        return CreerFournisseurRequest.class;
    }

    @Override
    public String creer(CreerFournisseurRequest f, ContexteCreation contexte) {
        return achatsService.creerFournisseurDepuisCircuit(f).toString();
    }
}
