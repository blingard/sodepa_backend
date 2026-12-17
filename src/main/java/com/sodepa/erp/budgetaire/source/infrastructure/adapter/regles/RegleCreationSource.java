package com.sodepa.erp.budgetaire.source.infrastructure.adapter.regles;

import com.sodepa.erp.budgetaire.source.application.inputs.CreerSourceInput;
import com.sodepa.erp.budgetaire.source.infrastructure.adapter.SourceFinancementAdapter;
import com.sodepa.erp.budgetaire.source.infrastructure.repo.SourceFinancementRepository;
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
 * Création d'une source de financement : libellé, type, bailleur d'un
 * partenaire (refus sous chacun de ces champs) ; une source de même libellé
 * est un doublon probable. Le code est attribué à la création réelle.
 */
@Component
public class RegleCreationSource implements RegleDeCreation<CreerSourceInput> {

    public static final String TYPE = "BUDGET_SOURCE_FINANCEMENT";

    private final ObjectFactory<SourceFinancementAdapter> sources;
    private final SourceFinancementRepository repository;

    /** L'adaptateur applique cette règle : il n'est résolu qu'à l'usage. */
    public RegleCreationSource(ObjectFactory<SourceFinancementAdapter> sources, SourceFinancementRepository repository) {
        this.sources = sources;
        this.repository = repository;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(CreerSourceInput f, Constats constats) {
        sources.getObject().controlerCreation(f, constats);
    }

    @Override
    public Optional<CleDoublon> cle(CreerSourceInput f) {
        return Optional.of(CleDoublon.probable("libelle", "libellé de la source de financement",
                CleMetier.de(f.libelle())));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        return RegleDeCreation.existants(TYPE, repository.memeLibelle(cle.valeur()));
    }
}
