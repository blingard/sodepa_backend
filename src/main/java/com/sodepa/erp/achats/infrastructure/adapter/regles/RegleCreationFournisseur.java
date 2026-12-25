package com.sodepa.erp.achats.infrastructure.adapter.regles;

import com.sodepa.erp.achats.infrastructure.repo.FournisseurRepository;
import com.sodepa.erp.achats.presentation.requests.CreerFournisseurRequest;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.Ressemblance;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * Création d'un fournisseur. Il ne désigne aucune autre fiche : rien à refuser
 * au-delà des annotations du formulaire. Un fournisseur de même raison sociale,
 * ou de même numéro de contribuable quand il est saisi, est un doublon
 * probable : aucune contrainte d'unicité ne couvre ces champs. Le code
 * ({@code FRN-AAAA-NNNN}) est attribué à la création réelle.
 */
@Component
@RequiredArgsConstructor
public class RegleCreationFournisseur implements RegleDeCreation<CreerFournisseurRequest> {

    public static final String TYPE = "FOURNISSEUR";

    private final FournisseurRepository repository;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(CreerFournisseurRequest f, Constats constats) {
        // Aucune référence à vérifier : les annotations du formulaire suffisent.
    }

    @Override
    public Optional<CleDoublon> cle(CreerFournisseurRequest f) {
        if (CleMetier.normaliser(f.getRaisonSociale()).isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(CleDoublon.probable("raisonSociale", "raison sociale ou numéro de contribuable",
                CleMetier.de(f.getRaisonSociale(), f.getNumeroContribuable())));
    }

    /** La clé porte la raison sociale puis le numéro de contribuable, vide s'il n'est pas saisi. */
    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        String valeur = cle.valeur();
        int separateur = valeur.lastIndexOf(CleMetier.SEPARATEUR);
        return RegleDeCreation.existants(TYPE,
                repository.memeFournisseur(valeur.substring(0, separateur), valeur.substring(separateur + 1)));
    }
}
