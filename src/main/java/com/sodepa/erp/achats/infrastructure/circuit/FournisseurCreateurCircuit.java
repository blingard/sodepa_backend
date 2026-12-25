package com.sodepa.erp.achats.infrastructure.circuit;

import com.sodepa.erp.achats.application.AchatsService;
import com.sodepa.erp.achats.infrastructure.adapter.regles.RegleCreationFournisseur;
import com.sodepa.erp.share.doublons.RegleDeCreation;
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
 * <p>Même contrôle que l'API : fournisseur de même raison sociale ou de même
 * numéro de contribuable (doublon probable, à motiver).</p>
 */
@Component
@RequiredArgsConstructor
public class FournisseurCreateurCircuit implements CreateurEntite<CreerFournisseurRequest> {

    public static final String TYPE = "FOURNISSEUR";

    private final AchatsService achatsService;
    private final RegleCreationFournisseur regleFournisseur;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public Class<CreerFournisseurRequest> formulaire() {
        return CreerFournisseurRequest.class;
    }

    /** Le motif de doublon passe par la saisie du circuit, pas par un champ du formulaire. */
    @Override
    public java.util.Set<String> champsIgnores() {
        return java.util.Set.of("motifDoublon");
    }

    @Override
    public RegleDeCreation<CreerFournisseurRequest> regle() {
        return regleFournisseur;
    }

    @Override
    public String creer(CreerFournisseurRequest f, ContexteCreation contexte) {
        return achatsService.creerFournisseurDepuisCircuit(f).toString();
    }
}
