package com.sodepa.erp.budgetaire.importation.application.outputs;

import com.sodepa.erp.budgetaire.importation.application.controle.ErreurBudget;
import com.sodepa.erp.budgetaire.importation.application.controle.LigneBudget;
import com.sodepa.erp.budgetaire.importation.application.controle.RapportBudget;
import com.sodepa.erp.budgetaire.ligne.application.outputs.TotalSectionOutput;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Aperçu d'un fichier de budget, avant toute écriture.
 *
 * @param valide        vrai si le fichier peut être soumis
 * @param nbLignes      lignes lues dans le fichier
 * @param totaux        nombre et crédit par section et par sens ; vide si le fichier a une erreur
 * @param totalCharges  dépenses, toutes sections, en FCFA
 * @param totalProduits recettes, toutes sections, en FCFA
 * @param dejaAuBudget  lignes du fichier que le budget porte déjà à l'identique, laissées de côté
 * @param nbErreurs     nombre total d'erreurs
 * @param erreurs       les premières erreurs, dans l'ordre du fichier
 */
public record RapportBudgetOutput(boolean valide, int nbLignes, List<TotalSectionOutput> totaux, long totalCharges,
                                  long totalProduits, int dejaAuBudget, int nbErreurs, List<ErreurBudget> erreurs) {

    /** Au-delà, l'écran n'aide plus : le fichier est à reprendre dans son ensemble. */
    static final int ERREURS_MAX = 200;

    public static RapportBudgetOutput depuis(int nbLignes, RapportBudget rapport) {
        List<ErreurBudget> premieres = rapport.erreurs().stream().limit(ERREURS_MAX).toList();
        if (!rapport.valide()) {
            return new RapportBudgetOutput(false, nbLignes, List.of(), 0, 0,
                    rapport.dejaAuBudget(), rapport.erreurs().size(), premieres);
        }
        Map<List<Object>, List<LigneBudget>> groupes = rapport.lignes().stream()
                .collect(Collectors.groupingBy(l -> List.of(l.section(), l.sens())));
        List<TotalSectionOutput> totaux = groupes.values().stream()
                .map(g -> new TotalSectionOutput(g.getFirst().section(), g.getFirst().sens(), g.size(),
                        g.stream().mapToLong(LigneBudget::credit).sum()))
                .sorted(Comparator.comparing(TotalSectionOutput::section).thenComparing(TotalSectionOutput::sens))
                .toList();
        return new RapportBudgetOutput(true, nbLignes, totaux, rapport.total(l -> l.sens() == SensBudgetaire.DEPENSE),
                rapport.total(l -> l.sens() == SensBudgetaire.RECETTE), rapport.dejaAuBudget(), 0, List.of());
    }
}
