package com.sodepa.erp.budgetaire.structure.infrastructure.adapter.regles;

import com.sodepa.erp.budgetaire.structure.application.inputs.CreerStructureInput;
import com.sodepa.erp.budgetaire.structure.infrastructure.adapter.StructureBudgetaireAdapter;
import com.sodepa.erp.budgetaire.structure.infrastructure.repo.StructureBudgetaireRepository;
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
 * Déclaration d'une structure budgétaire : unité active de l'organigramme,
 * ordonnateur de cette unité, service d'engagement de son sous-arbre (refus
 * sous chacun de ces champs) ; une unité n'est déclarée qu'une fois
 * (contrainte unique en base), en base comme en attente.
 */
@Component
public class RegleCreationStructure implements RegleDeCreation<CreerStructureInput> {

    public static final String TYPE = "BUDGET_STRUCTURE";

    private final ObjectFactory<StructureBudgetaireAdapter> structures;
    private final StructureBudgetaireRepository repository;

    /** L'adaptateur applique cette règle : il n'est résolu qu'à l'usage. */
    public RegleCreationStructure(ObjectFactory<StructureBudgetaireAdapter> structures,
                                  StructureBudgetaireRepository repository) {
        this.structures = structures;
        this.repository = repository;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(CreerStructureInput f, Constats constats) {
        structures.getObject().controlerCreation(f, constats);
    }

    @Override
    public Optional<CleDoublon> cle(CreerStructureInput f) {
        return f.uniteId() == null ? Optional.empty()
                : Optional.of(CleDoublon.certaine("uniteId", "unité", CleMetier.de(f.uniteId())));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        return RegleDeCreation.existants(TYPE, repository.memeUnite(cle.valeur()));
    }
}
