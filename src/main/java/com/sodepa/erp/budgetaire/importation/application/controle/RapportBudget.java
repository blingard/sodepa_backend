package com.sodepa.erp.budgetaire.importation.application.controle;

import java.util.List;
import java.util.function.Predicate;

/**
 * Résultat des contrôles d'un fichier de budget.
 *
 * @param lignes  lignes sans erreur ; toutes celles du fichier s'il est valide
 * @param erreurs dans l'ordre du fichier
 */
public record RapportBudget(List<LigneBudget> lignes, List<ErreurBudget> erreurs) {

    public boolean valide() {
        return erreurs.isEmpty();
    }

    public long total(Predicate<LigneBudget> filtre) {
        return lignes.stream().filter(filtre).mapToLong(LigneBudget::credit).sum();
    }
}
