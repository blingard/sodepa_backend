package com.sodepa.erp.budgetaire.nature.infrastructure.adapter.regles;

import com.sodepa.erp.budgetaire.nature.application.inputs.CreerNatureInput;
import com.sodepa.erp.budgetaire.nature.infrastructure.adapter.NatureBudgetaireAdapter;
import com.sodepa.erp.budgetaire.nature.infrastructure.repo.NatureBudgetaireRepository;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.Ressemblance;
import org.springframework.beans.factory.ObjectFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * Création d'une nature budgétaire : libellé, section, sens, et compte du
 * plan comptable cohérent avec eux (refus sous chacun de ces champs) ; une
 * nature de même libellé est un doublon probable. Le code est attribué à la
 * création réelle.
 */
@Component
public class RegleCreationNature implements RegleDeCreation<CreerNatureInput> {

    public static final String TYPE = "BUDGET_NATURE";

    private final ObjectFactory<NatureBudgetaireAdapter> natures;
    private final NatureBudgetaireRepository repository;

    /** L'adaptateur applique cette règle : il n'est résolu qu'à l'usage. */
    public RegleCreationNature(ObjectFactory<NatureBudgetaireAdapter> natures, NatureBudgetaireRepository repository) {
        this.natures = natures;
        this.repository = repository;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(CreerNatureInput f, Constats constats) {
        natures.getObject().controlerCreation(f, constats);
    }

    @Override
    public Optional<CleDoublon> cle(CreerNatureInput f) {
        return Optional.of(CleDoublon.probable("libelle", "libellé de la nature", CleMetier.de(f.libelle())));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        return RegleDeCreation.existants(TYPE, repository.memeLibelle(cle.valeur()));
    }
}
