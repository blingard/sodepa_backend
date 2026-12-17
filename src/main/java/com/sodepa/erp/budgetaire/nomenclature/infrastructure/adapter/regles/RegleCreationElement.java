package com.sodepa.erp.budgetaire.nomenclature.infrastructure.adapter.regles;

import com.sodepa.erp.budgetaire.nomenclature.application.inputs.CreerElementInput;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.adapter.NomenclatureAdapter;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.repo.ElementProgrammatiqueRepository;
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
 * Création d'un élément de la nomenclature : niveau, libellé, parent actif du
 * niveau juste au-dessus, responsable d'un programme, indicateurs (refus sous
 * chacun de ces champs) ; un élément de même libellé sous le même parent (ou
 * parmi les programmes) est un doublon probable. Le code est attribué à la
 * création réelle, d'après le rang de l'élément sous son parent.
 */
@Component
public class RegleCreationElement implements RegleDeCreation<CreerElementInput> {

    public static final String TYPE = "BUDGET_NOMENCLATURE";

    /** Ce que la clé met à la place du parent d'un programme ; la requête en base fait de même. */
    public static final String RACINE = "racine";

    private final ObjectFactory<NomenclatureAdapter> nomenclature;
    private final ElementProgrammatiqueRepository repository;

    /** L'adaptateur applique cette règle : il n'est résolu qu'à l'usage. */
    public RegleCreationElement(ObjectFactory<NomenclatureAdapter> nomenclature,
                                ElementProgrammatiqueRepository repository) {
        this.nomenclature = nomenclature;
        this.repository = repository;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(CreerElementInput f, Constats constats) {
        nomenclature.getObject().controlerCreation(f, constats);
    }

    @Override
    public Optional<CleDoublon> cle(CreerElementInput f) {
        if (f.libelle() == null || f.libelle().isBlank()) {
            return Optional.empty();
        }
        return Optional.of(CleDoublon.probable("libelle", "libellé sous le même parent",
                CleMetier.de(f.parentId() != null ? f.parentId() : RACINE, f.libelle())));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        return RegleDeCreation.existants(TYPE, repository.memeLibelleSousLeMemeParent(cle.valeur()));
    }
}
