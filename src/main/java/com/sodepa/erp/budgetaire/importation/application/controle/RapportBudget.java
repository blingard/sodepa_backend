package com.sodepa.erp.budgetaire.importation.application.controle;

import java.util.List;
import java.util.function.Predicate;

/**
 * Résultat des contrôles d'un fichier de budget.
 *
 * @param lignes  lignes sans erreur à créer ; toutes celles du fichier s'il est valide, sauf celles déjà au budget
 * @param erreurs dans l'ordre du fichier
 * @param dejaAuBudget lignes du fichier que le budget porte déjà à l'identique : rien à créer
 */
public record RapportBudget(List<LigneBudget> lignes, List<ErreurBudget> erreurs, int dejaAuBudget) {

    public boolean valide() {
        return erreurs.isEmpty();
    }

    public long total(Predicate<LigneBudget> filtre) {
        return lignes.stream().filter(filtre).mapToLong(LigneBudget::credit).sum();
    }
}
