package com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.circuit;

import com.sodepa.erp.budgetaire.ligne.application.ImputationSaisie;
import com.sodepa.erp.budgetaire.ligne.application.LignesImputables;
import com.sodepa.erp.share.doublons.Constat;
import com.sodepa.erp.workflow.application.creation.FournisseurReferences;
import com.sodepa.erp.workflow.application.creation.OptionReference;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Lignes budgétaires imputables, pour le champ {@code ligneBudgetaireId} des
 * saisies de circuit (expression de besoin, dossier de commande, dépense de
 * régie) : la liste ne propose que les lignes des exercices non clos, comme
 * {@code GET /api/budget/lignes/imputables}. Une ligne déjà choisie se
 * retrouve quel que soit son exercice, pour l'afficher ; son imputabilité
 * est contrôlée par la règle de création du module
 * ({@code LIGNE_BUDGETAIRE_INTROUVABLE}). Une ligne inconnue saisie à une
 * étape est refusée sous le même code que la création directe, plutôt que
 * par le refus générique des circuits.
 */
@Component
@RequiredArgsConstructor
public class LignesImputablesReferencesCircuit implements FournisseurReferences {

    public static final String TYPE = "BUDGET_LIGNE_IMPUTABLE";

    private final LignesImputables lignes;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public List<OptionReference> rechercher(String recherche, int max) {
        return lignes.rechercher(recherche).stream()
                .limit(Math.max(1, max))
                .map(LignesImputablesReferencesCircuit::option)
                .toList();
    }

    @Override
    public Optional<OptionReference> trouver(String valeur, ReferenceCible.Cle cle) {
        if (valeur == null || valeur.isBlank()) {
            return Optional.empty();
        }
        try {
            return lignes.ligne(UUID.fromString(valeur.strip())).map(LignesImputablesReferencesCircuit::option);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    @Override
    public Optional<Constat> refusIntrouvable(String champ, String valeur) {
        return Optional.of(Constat.refus(champ, LignesImputables.INTROUVABLE,
                ImputationSaisie.MESSAGE_LIGNE_INTROUVABLE));
    }

    private static OptionReference option(LignesImputables.LigneImputable l) {
        return new OptionReference(l.id().toString(), l.reference(),
                l.reference() + " — " + l.libelle() + " (exercice " + l.exercice() + ")");
    }
}
