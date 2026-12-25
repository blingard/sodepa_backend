package com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.regles;

import com.sodepa.erp.budgetaire.ligne.application.inputs.CreerLigneInput;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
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
 * Création d'une ligne budgétaire : crédit, exercice en préparation,
 * dimensions actives, élément au niveau le plus fin, source cohérente avec la
 * nature (refus sous chacun de ces champs) ; la combinaison exercice ×
 * structure × élément × nature est unique (contrainte en base), en base comme
 * en attente. Le doublon se signale sur l'ensemble du formulaire.
 */
@Component
public class RegleCreationLigne implements RegleDeCreation<CreerLigneInput> {

    public static final String TYPE = "BUDGET_LIGNE";

    private final ObjectFactory<LigneBudgetaireAdapter> lignes;
    private final LigneBudgetaireRepository repository;

    /** L'adaptateur applique cette règle : il n'est résolu qu'à l'usage. */
    public RegleCreationLigne(ObjectFactory<LigneBudgetaireAdapter> lignes, LigneBudgetaireRepository repository) {
        this.lignes = lignes;
        this.repository = repository;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(CreerLigneInput f, Constats constats) {
        lignes.getObject().controlerCreation(f, constats);
    }

    /** Même combinaison que l'identifiant d'une ligne ({@link LigneBudgetaireAdapter#identifiantPour}). */
    @Override
    public Optional<CleDoublon> cle(CreerLigneInput f) {
        if (f.exerciceId() == null || f.structureId() == null || f.elementId() == null || f.natureId() == null) {
            return Optional.empty();
        }
        return Optional.of(CleDoublon.certaine(null, "combinaison exercice, structure, élément et nature",
                CleMetier.de(f.exerciceId(), f.structureId(), f.elementId(), f.natureId())));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        return RegleDeCreation.existants(TYPE, repository.memeCombinaison(cle.valeur()));
    }
}
